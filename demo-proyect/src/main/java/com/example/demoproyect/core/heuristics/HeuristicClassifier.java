package com.example.demoproyect.core.heuristics;

import com.example.demoproyect.core.Classifier;
import com.example.demoproyect.core.model.Classification;
import com.example.demoproyect.core.model.ScanResult;
import com.example.demoproyect.core.model.SourceClass;
import com.example.demoproyect.core.model.TargetLayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class HeuristicClassifier implements Classifier {
    @Override
    public List<Classification> classify(ScanResult scan) throws Exception {
        List<Classification> out = new ArrayList<>();
        for (SourceClass c : scan.classes()) {
            Set<String> imps = c.imports();
            List<String> ann = c.annotations();
            TargetLayer layer;
            String reason;
            if (ann.stream().anyMatch(a -> a.endsWith("RestController") || a.endsWith("Controller") || a.endsWith("GraphQlController") || a.endsWith("MessageMapping"))
                    || imps.stream().anyMatch(s -> s.contains("org.springframework.kafka.annotation.KafkaListener") || s.contains("org.springframework.amqp.rabbit.annotation.RabbitListener"))) {
                layer = TargetLayer.ADAPTER_IN;
                reason = "Annotations/listeners de entrada";
            } else if (ann.stream().anyMatch(a -> a.endsWith("FeignClient"))
                    || imps.stream().anyMatch(s -> s.contains("RestTemplate") || s.contains("WebClient") || s.contains("KafkaTemplate") || s.contains("JmsTemplate") || s.contains("Sftp"))) {
                layer = TargetLayer.ADAPTER_OUT;
                reason = "Cliente externo/Plantillas IO";
            } else if (ann.stream().anyMatch(a -> a.endsWith("Service"))) {

                if (imps.stream().anyMatch(s -> s.startsWith("org.springframework.data") || s.contains("feign") || s.contains("webclient") || s.contains("jms") || s.contains("kafka"))) {
                    layer = TargetLayer.ADAPTER_OUT;
                    reason = "Service con dependencias tecnológicas";
                } else {
                    layer = TargetLayer.APPLICATION;
                    reason = "Service de orquestación";
                }
            } else if (ann.stream().anyMatch(a -> a.endsWith("Entity") || a.endsWith("Document") || a.endsWith("Embeddable"))) {
                layer = TargetLayer.DOMAIN;
                reason = "Entidad/Documento";
            } else if (imps.stream().anyMatch(s -> s.startsWith("org.springframework.context.annotation") || s.startsWith("org.springframework.security"))) {
                layer = TargetLayer.INFRASTRUCTURE;
                reason = "Configuración/Seguridad";
            } else if (imps.stream().anyMatch(s -> s.startsWith("org.springframework.data.jpa.repository") || s.startsWith("org.springframework.data.mongodb.repository"))) {
                layer = TargetLayer.ADAPTER_OUT;
                reason = "Repositorio Spring Data (impl)";
            } else {
                layer = TargetLayer.APPLICATION;
                reason = "Default conservador";
            }
            out.add(new Classification(c, layer, reason));
        }
        return out;
    }
}
