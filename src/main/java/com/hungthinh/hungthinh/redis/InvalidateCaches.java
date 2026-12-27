package com.hungthinh.hungthinh.redis;
import java.lang.annotation.*;
@Target(ElementType.METHOD) @Retention(RetentionPolicy.RUNTIME)
public @interface InvalidateCaches { String[] value(); }
