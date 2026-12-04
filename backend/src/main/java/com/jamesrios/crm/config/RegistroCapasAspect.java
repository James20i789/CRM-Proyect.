package com.jamesrios.crm.config;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class RegistroCapasAspect {
    private static final Logger LOG = LoggerFactory.getLogger(RegistroCapasAspect.class);

    @Around("execution(public * com.jamesrios.crm.service.ConsultaEmpresarialService.*(..))")
    public Object consulta(ProceedingJoinPoint llamada) throws Throwable {
        long inicio = System.nanoTime();
        try {
            return llamada.proceed();
        } finally {
            LOG.atInfo().addKeyValue("consulta", llamada.getSignature().getName())
                    .addKeyValue("duracionMs", (System.nanoTime() - inicio) / 1_000_000)
                    .log("Fin de consulta empresarial");
        }
    }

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
