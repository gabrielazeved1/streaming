package com.streaming.media.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
@EnableAsync
@EnableConfigurationProperties(MediaProperties.class)
class MediaConfig {

    // uma conversão por vez, para o ffmpeg não disputar a cpu e a memória da máquina com a api (adr-0005)
    // no desligamento o ffmpeg morre junto, e a recuperação da próxima subida marca o filme (rn07)
    @Bean
    ThreadPoolTaskExecutor transcodingExecutor(MediaProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        // quem limita a fila é o ConversionSlots; a posição a mais cobre o job que já liberou o lugar mas ainda
        // ocupa a thread, para o executor nunca recusar um envio aceito
        executor.setQueueCapacity(properties.transcodeQueueCapacity() + 1);
        executor.setThreadNamePrefix("transcode-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        return executor;
    }
}
