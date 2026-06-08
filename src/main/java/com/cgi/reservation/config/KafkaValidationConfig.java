package com.cgi.reservation.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListenerConfigurer;
import org.springframework.kafka.config.KafkaListenerEndpointRegistrar;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

/**
 * Unlike Spring MVC (where @Valid on a @RequestBody is validated automatically), a @KafkaListener
 * only validates its @Valid/@Validated payload when a Validator has been registered on the
 * endpoint registrar. Without this, malformed events flow straight into the listener body instead
 * of being rejected. A rejected payload throws MethodArgumentNotValidException, which
 * KafkaConfig's DefaultErrorHandler treats as non-retryable and routes straight to the DLT.
 */
@Configuration
public class KafkaValidationConfig implements KafkaListenerConfigurer {

    @Override
    public void configureKafkaListeners(KafkaListenerEndpointRegistrar registrar) {
        registrar.setValidator(payloadValidator());
    }

    private static LocalValidatorFactoryBean payloadValidator() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        return validator;
    }
}
