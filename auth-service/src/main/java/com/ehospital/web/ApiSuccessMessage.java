package com.ehospital.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Message placed in {@link ApiEnvelope#getMessage()} for successful handler responses (see {@link GlobalResponseHandler}).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiSuccessMessage {

    String value();
}
