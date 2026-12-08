package com.muqiu.managentcenter.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;

/**
 * 注入点护栏：Spring 组件若存在多个构造器，必须有且只有一个标注 {@code @Autowired}。
 * 这条护栏来自真实事故——两次给组件加第二个构造器后忘记标注，后端启动失败并对外 502。
 */
class SpringInjectionPointTest {
    private List<Class<?>> springComponents() throws ClassNotFoundException {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        for (var annotation : List.of(Component.class, Service.class, Repository.class, Controller.class,
                org.springframework.context.annotation.Configuration.class)) {
            scanner.addIncludeFilter(new AnnotationTypeFilter(annotation));
        }
        List<Class<?>> components = new ArrayList<>();
        for (var candidate : scanner.findCandidateComponents("com.muqiu.managentcenter")) {
            components.add(Class.forName(candidate.getBeanClassName()));
        }
        return components;
    }

    @Test
    void multiConstructorComponentsDeclareExactlyOneInjectionPoint() throws Exception {
        List<String> violations = new ArrayList<>();
        for (Class<?> component : springComponents()) {
            List<Constructor<?>> publicConstructors = new ArrayList<>();
            for (Constructor<?> constructor : component.getDeclaredConstructors()) {
                if (Modifier.isPublic(constructor.getModifiers())) publicConstructors.add(constructor);
            }
            if (publicConstructors.size() <= 1) continue;
            long annotated = publicConstructors.stream().filter(c -> c.isAnnotationPresent(Autowired.class)).count();
            if (annotated != 1) {
                violations.add(component.getName() + " 有 " + publicConstructors.size()
                        + " 个 public 构造器，但标注 @Autowired 的只有 " + annotated + " 个");
            }
        }
        assertThat(violations).as("多构造器组件必须唯一标注注入点").isEmpty();
    }

    @Test
    void scannerActuallyFindsComponents() throws Exception {
        // 防止扫描范围写错导致护栏形同虚设。
        assertThat(springComponents().size()).isGreaterThan(20);
    }
}
