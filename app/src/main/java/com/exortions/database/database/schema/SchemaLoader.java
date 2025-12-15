package com.exortions.database.database.schema;

import com.exortions.database.database.annotations.Table;
import com.exortions.database.utils.Logger;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ScanResult;

import java.util.ArrayList;
import java.util.List;

public class SchemaLoader {

    private SchemaLoader() {}

    public static List<Class<?>> findEntities(String basePackage) {
        List<Class<?>> entities = new ArrayList<>();

        try (ScanResult scan = new ClassGraph()
                .enableAnnotationInfo()
                .scan()) {

            scan.getClassesWithAnnotation(Table.class.getName()).forEach(ci -> {
                try {
                    entities.add(ci.loadClass());
                } catch (Throwable t) {
                    Logger.error("Schema Loader", "Failed to load class: " + ci.getName(), t);
                }
            });
        }

        Logger.info("Schema Loader", "Loaded " + entities.size() + " schemas");
        return entities;
    }

}
