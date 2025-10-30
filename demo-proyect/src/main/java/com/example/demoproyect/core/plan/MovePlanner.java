package com.example.demoproyect.core.plan;

import com.example.demoproyect.core.model.Classification;
import com.example.demoproyect.core.model.MovePlan;

import java.util.ArrayList;
import java.util.List;

public class MovePlanner {
    private final String base;

    public MovePlanner(String basePackage) {
        // quita puntos finales y espacios
        this.base = basePackage == null ? "" : basePackage.trim().replaceAll("\\.+$", "");
        if (this.base.isBlank()) {
            throw new IllegalArgumentException("basePackage no puede ser vacío");
        }
    }


    public List<MovePlan> plan(List<Classification> cls) {
        List<MovePlan> plans = new ArrayList<>();
        for (Classification c : cls) {
            String target = switch (c.layer()) {
                case DOMAIN -> base + ".domain";
                case APPLICATION -> base + ".application";
                case ADAPTER_IN -> base + ".adapters.in";
                case ADAPTER_OUT -> base + ".adapters.out";
                case INFRASTRUCTURE -> base + ".infrastructure";
            };
            // seguridad extra por si algo quedó raro:
            target = target.replaceAll("\\.{2,}", ".");  // colapsa .. a .
            plans.add(new MovePlan(c.src(), target, c.layer()));
        }
        return plans;
    }
}
