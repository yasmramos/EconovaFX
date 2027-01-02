package com.econovafx.modules.core.config;

import com.econovafx.modules.core.security.*;
import io.avaje.inject.Bean;
import io.avaje.inject.Factory;
import io.avaje.inject.aop.AspectProvider;

/**
 * Wires the security annotations to their interceptors.
 *
 * <p>Avaje Inject only creates a proxy for a bean whose annotation is itself
 * annotated with {@link io.avaje.inject.aop.Aspect}, and the proxy resolves an
 * {@code AspectProvider<ThatAnnotation>} bean. Declaring the interceptors as
 * plain {@code MethodInterceptor} beans - which is what this module used to do -
 * left the annotations without a proxy, so {@code @RequiresTenant} and the other
 * three guards were documentation only.
 */
@Factory
public class SecurityModule {

    /**
     * Guard for {@code @RequiresTenant}: refuses to run a tenant-scoped method
     * when no company is selected.
     */
    @Bean
    public AspectProvider<RequiresTenant> tenantValidation() {
        return (method, annotation) -> new TenantValidationInterceptor();
    }

    /**
     * Guard for {@code @RequiresAuthentication}: refuses to run when nobody is
     * logged in.
     */
    @Bean
    public AspectProvider<RequiresAuthentication> authentication() {
        return (method, annotation) -> new AuthenticationInterceptor();
    }

    /**
     * Guard for {@code @RequiresRole}: the current user must hold the roles the
     * annotation names.
     */
    @Bean
    public AspectProvider<RequiresRole> role() {
        return (method, annotation) -> new RoleInterceptor();
    }

    /**
     * Guard for {@code @RequiresPermission}: the current user must hold the
     * permissions the annotation names.
     */
    @Bean
    public AspectProvider<RequiresPermission> permission() {
        return (method, annotation) -> new PermissionInterceptor();
    }
}
