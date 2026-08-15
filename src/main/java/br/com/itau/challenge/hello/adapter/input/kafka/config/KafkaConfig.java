package br.com.itau.challenge.hello.adapter.input.kafka.config;

import br.com.itau.challenge.hello.domain.exception.InvalidAccountException;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;import tools.jackson.core.JacksonException;

@Configuration
public class KafkaConfig
{
    @Value("${create-account.topic-name}")
    private String createAccountTopic;

    @Bean
    public NewTopic createAccountDeadLetterTopic()
    {
        return TopicBuilder.name(createAccountTopic + "-dlt")
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public DefaultErrorHandler errorHandler(KafkaTemplate<String, String> kafkaTemplate)
    {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate);
        FixedBackOff backOff = new FixedBackOff(1000L, 3L);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);
        errorHandler.addNotRetryableExceptions(IllegalArgumentException.class, InvalidAccountException.class, JacksonException.class);

        return errorHandler;
    }
}
