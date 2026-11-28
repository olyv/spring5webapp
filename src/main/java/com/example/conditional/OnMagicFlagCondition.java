package com.example.conditional;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Custom Spring {@link Condition} that matches only when {@code lab.custom.flag=enable-magic}.
 */
public class OnMagicFlagCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String flag = context.getEnvironment().getProperty("lab.custom.flag");
        return "enable-magic".equalsIgnoreCase(flag);
    }
}
