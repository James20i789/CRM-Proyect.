package com.jamesrios.crm.config;

import jakarta.persistence.EntityManager;
import java.sql.Connection;
import java.sql.SQLException;
import org.hibernate.Session;
import org.slf4j.MDC;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaDialect;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionDefinition;

@Configuration
public class AuditoriaConfig {
    @Bean
    static BeanPostProcessor dialectoDeAuditoria() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String nombre) {
                if (bean instanceof LocalContainerEntityManagerFactoryBean fabrica) {
                    fabrica.setJpaDialect(new DialectoAuditado());
                }
                return bean;
            }
        };
    }

    // JpaTransactionManager obtiene el dialecto de la fábrica al inicializarse.
    static class DialectoAuditado extends HibernateJpaDialect {
        @Override
        public Object beginTransaction(EntityManager em, TransactionDefinition definicion) throws SQLException {
            Object transaccion = super.beginTransaction(em, definicion);
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (!definicion.isReadOnly() && auth != null && auth.isAuthenticated()
                    && !(auth instanceof AnonymousAuthenticationToken)) {
                em.unwrap(Session.class).doWork(c -> guardarActor(c, auth.getName(), MDC.get("traceId")));
            }
            return transaccion;
        }

        private void guardarActor(Connection conexion, String actor, String traza) throws SQLException {
            try (var stmt = conexion.prepareStatement("insert into ACTOR_TRANSACCION (ACTOR, TRAZA) values (?, ?)")) {
                stmt.setString(1, actor);
                stmt.setString(2, traza);
                stmt.executeUpdate();
            }
        }
    }
}
