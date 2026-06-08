package com.cgi.reservation.config;

import com.cgi.reservation.exception.InvalidPaymentEventException;
import jakarta.validation.ConstraintViolationException;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.messaging.handler.annotation.support.MethodArgumentNotValidException;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Spring Boot's KafkaAutoConfiguration
 */
@Configuration
public class KafkaConfig {

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> kafkaTemplate) {
        // Pin the DLT name to "<topic>.DLT". Spring Kafka 4's default suffix is "-dlt"; the rest
        // of the project (topic provisioning, ops runbooks, tests) uses the conventional ".DLT".
        // Partition -1 lets the producer choose, so a DLT with fewer partitions than the source
        // topic still works.
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, exception) -> new TopicPartition(record.topic() + ".DLT", -1));

        // 2 retries with 1s gap, then recover (DLT). Total 3 attempts per record.
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2));

        // Unrecoverable shape problems — retrying the same bytes will fail the same way.
        handler.addNotRetryableExceptions(
                MethodArgumentNotValidException.class,
                ConstraintViolationException.class,
                InvalidPaymentEventException.class,
                DeserializationException.class
        );
        return handler;
    }
}
