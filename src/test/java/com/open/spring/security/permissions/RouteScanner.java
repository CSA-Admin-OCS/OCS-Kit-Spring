package com.open.spring.security.permissions;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Lists every route the controllers map, the way Spring MVC will route them, without starting the application.
 * It is what lets a test say "every route is in permissions.json" (the Flask backend has the same check:
 * {@code python -m permissions --check}).
 *
 * <p>A route is a method and a pattern. A mapping with no method means "any method", written {@code *}.
 */
public final class RouteScanner {

    public record Route(String method, String pattern, String handler) {
        public String request() {
            return method + " " + pattern;
        }
    }

    private RouteScanner() {
    }

    public static List<Route> scan(String basePackage) {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));   // @RestController counts too
        PathPatternParser parser = PermissionPolicy.newParser();

        Set<Route> routes = new LinkedHashSet<>();
        for (BeanDefinition definition : scanner.findCandidateComponents(basePackage)) {
            Class<?> type;
            try {
                type = ClassUtils.forName(definition.getBeanClassName(), RouteScanner.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            if (isTestClass(type)) {
                continue;
            }
            RequestMapping onType = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
            List<String> prefixes = paths(onType);
            for (Method method : ReflectionUtils.getUniqueDeclaredMethods(type, ReflectionUtils.USER_DECLARED_METHODS)) {
                RequestMapping onMethod = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (onMethod == null) {
                    continue;
                }
                List<String> methods = new ArrayList<>();
                for (RequestMethod rm : onMethod.method()) {
                    methods.add(rm.name());
                }
                if (methods.isEmpty() && onType != null) {
                    for (RequestMethod rm : onType.method()) {
                        methods.add(rm.name());
                    }
                }
                if (methods.isEmpty()) {
                    methods.add("*");
                }
                for (String prefix : prefixes) {
                    for (String path : paths(onMethod)) {
                        PathPattern combined = parser.parse(prefix).combine(parser.parse(path));
                        for (String httpMethod : methods) {
                            routes.add(new Route(httpMethod, combined.getPatternString(),
                                    type.getSimpleName() + "." + method.getName()));
                        }
                    }
                }
            }
        }
        List<Route> sorted = new ArrayList<>(routes);
        sorted.sort(Comparator.comparing(Route::pattern).thenComparing(Route::method));
        return sorted;
    }

    /** Tests define small controllers of their own to exercise the security chain; they are not part of the application. */
    private static boolean isTestClass(Class<?> type) {
        var source = type.getProtectionDomain().getCodeSource();
        return source != null && source.getLocation().getPath().contains("test-classes");
    }

    private static List<String> paths(RequestMapping mapping) {
        List<String> paths = new ArrayList<>();
        if (mapping != null) {
            for (String path : mapping.path()) {
                paths.add(path);
            }
        }
        if (paths.isEmpty()) {
            paths.add("");
        }
        return paths;
    }
}
