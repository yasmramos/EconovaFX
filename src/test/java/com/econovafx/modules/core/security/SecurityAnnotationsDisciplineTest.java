package com.econovafx.modules.core.security;

import com.econovafx.modules.core.config.SecurityModule;
import com.econovafx.modules.core.model.User;
import io.avaje.inject.aop.Aspect;
import io.avaje.inject.aop.AspectProvider;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the wiring of the security annotations.
 *
 * <p>Avaje Inject only generates a proxy for a bean whose annotation carries
 * {@code @Aspect}, and the proxy resolves an {@code AspectProvider<Annotation>}
 * bean. Without both halves the annotation compiles, reads like a guard and does
 * nothing at all - which is exactly what happened to all four of these. The other
 * half is the annotation <em>value</em>: a permission code that no role can hold,
 * or a role name that does not exist, silently denies (or never matches) every
 * call.
 */
class SecurityAnnotationsDisciplineTest {

    private static final Path SOURCES = Path.of("src/main/java");

    private static final List<Class<? extends Annotation>> GUARDS = List.of(
            RequiresTenant.class,
            RequiresAuthentication.class,
            RequiresRole.class,
            RequiresPermission.class);

    @Test
    void everyGuardIsAnAspect() {
        for (Class<? extends Annotation> guard : GUARDS) {
            assertTrue(guard.isAnnotationPresent(Aspect.class),
                    "@" + guard.getSimpleName() + " must carry @Aspect, otherwise Avaje Inject "
                            + "generates no proxy and the guard never runs");
        }
    }

    @Test
    void everyGuardHasAnAspectProvider() {
        Set<Type> provided = Arrays.stream(SecurityModule.class.getDeclaredMethods())
                .map(Method::getGenericReturnType)
                .filter(type -> type instanceof ParameterizedType)
                .map(type -> (ParameterizedType) type)
                .filter(type -> type.getRawType() == AspectProvider.class)
                .map(type -> type.getActualTypeArguments()[0])
                .collect(Collectors.toSet());

        for (Class<? extends Annotation> guard : GUARDS) {
            assertTrue(provided.contains(guard),
                    "SecurityModule must publish an AspectProvider<" + guard.getSimpleName()
                            + ">; the generated proxy looks it up by type");
        }
    }

    @Test
    void everyPermissionUsedInAnAnnotationIsDeclared() {
        Set<String> declared = Permissions.getAllPermissions().stream()
                .map(Permission::getCode)
                .collect(Collectors.toSet());

        List<String> codes = annotationValues("RequiresPermission");
        assertTrue(codes.size() >= 4,
                "the scan must find the guards in use, found: " + codes);
        for (String code : codes) {
            assertTrue(declared.contains(code),
                    "@RequiresPermission(\"" + code + "\") names a permission no role can hold; "
                            + "declared codes: " + declared);
        }
    }

    @Test
    void everyRoleUsedInAnAnnotationIsDeclared() {
        Set<String> roles = Arrays.stream(User.UserRole.values())
                .map(Enum::name)
                .collect(Collectors.toSet());

        for (String role : annotationValues("RequiresRole")) {
            assertTrue(roles.contains(role),
                    "@RequiresRole(\"" + role + "\") names a role that does not exist; "
                            + "declared roles: " + roles);
        }
    }

    /**
     * Collects the string values of every {@code @RequiresX(...)} in the sources.
     */
    private static List<String> annotationValues(String annotation) {
        Pattern usage = Pattern.compile("@" + annotation + "\\s*\\(([^)]*)\\)");
        Pattern literal = Pattern.compile("\"([^\"]*)\"");
        List<String> values = new ArrayList<>();

        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher matcher = usage.matcher(Files.readString(file));
                while (matcher.find()) {
                    Matcher value = literal.matcher(matcher.group(1));
                    while (value.find()) {
                        values.add(value.group(1));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        return values;
    }
}
