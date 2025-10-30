package com.example.demoproyect.core.model;

public record MovePlan(
        SourceClass src,
        String targetPackage,
        TargetLayer layer
) {
    @Override
    public String toString() {
        return "%s.%s -> %s (%s)"
                .formatted(src.pkg(), src.name(), targetPackage, layer);
    }
}
