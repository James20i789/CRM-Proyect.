package com.jamesrios.crm.config;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class RegistroCapasAspect {
    private static final Logger LOG = LoggerFactory.getLogger(RegistroCapasAspect.class);

    @Before("within(com.jamesrios.crm.service..*)")
    public void servicio(JoinPoint llamada) {
        registrar("servicio", llamada);
    }

    @Before("bean(*Repository) && this(org.springframework.data.repository.Repository) && execution(public * *(..))")
    public void repositorio(JoinPoint llamada) {
        registrar("repositorio", llamada);
    }

    private void registrar(String capa, JoinPoint llamada) {
        LOG.atDebug().addKeyValue("capa", capa)
                .addKeyValue("operacion", llamada.getSignature().toShortString())
                .log("Operación de capa");
    }
}
