package ru.spbstu.schedule.backend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import ru.spbstu.schedule.common.ruz.RuzClient;

@Configuration
class RuzConfig {

    @Bean
    RuzClient ruzClient(@Value("${ruz.base-url}") String baseUrl,
                        @Value("${ruz.connect-timeout-ms}") int connectTimeout,
                        @Value("${ruz.read-timeout-ms}") int readTimeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return new RuzClient(RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build());
    }
}
