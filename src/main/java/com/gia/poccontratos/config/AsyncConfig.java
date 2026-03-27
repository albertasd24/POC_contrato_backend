package com.gia.poccontratos.config;


import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Configuración del pool de hilos para generación asíncrona de contratos.
 *
 * <p>El pool está dimensionado para manejar hasta 5 jobs simultáneos,
 * suficiente para 1-5 plantillas con generaciones masivas ocasionales.</p>
 */
@Configuration
@EnableAsync
public class AsyncConfig {
    /**
     * Executor dedicado para generación masiva de contratos.
     * Separado del executor por defecto para no bloquear otras operaciones.
     */
    @Bean(name = "contractExecutor")
    public Executor contractExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);      // 2 jobs en paralelo mínimo
        executor.setMaxPoolSize(5);       // máximo 5 jobs simultáneos
        executor.setQueueCapacity(20);    // cola de espera
        executor.setThreadNamePrefix("contract-bulk-");
        executor.initialize();
        return executor;
    }
}
