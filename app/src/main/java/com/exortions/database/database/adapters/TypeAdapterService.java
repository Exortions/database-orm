package com.exortions.database.database.adapters;

import com.exortions.database.utils.Logger;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ClassInfo;
import io.github.classgraph.ScanResult;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;

public class TypeAdapterService {

    public static void discoverAndRegister() {
        int count = 0;

        String BASE_PACKAGE = "com.exortions.skyblock.core.database.adapters";
        try (ScanResult scanResult = new ClassGraph()
                .enableClassInfo()
                .acceptPackages(BASE_PACKAGE)
                .scan()) {

            for (ClassInfo classInfo : scanResult.getClassesImplementing(TypeAdapter.class.getName())) {
                Class<?> clazz = classInfo.loadClass();
                if (clazz.isInterface() || java.lang.reflect.Modifier.isAbstract(clazz.getModifiers()))
                    continue;

                Type[] genericInterfaces = clazz.getGenericInterfaces();
                if (genericInterfaces.length == 0 || !(genericInterfaces[0] instanceof ParameterizedType parameterized))
                    continue;

                Type actualType = parameterized.getActualTypeArguments()[0];
                if (!(actualType instanceof Class<?> targetClass))
                    continue;

                try {
                    Object instance = clazz.getDeclaredConstructor().newInstance();

                    // Safe unchecked cast bridge
                    @SuppressWarnings("unchecked")
                    TypeAdapter<Object> adapter = (TypeAdapter<Object>) instance;
                    @SuppressWarnings("unchecked")
                    Class<Object> type = (Class<Object>) targetClass;

                    TypeAdapterRegistry.register(type, adapter);

                    Logger.info("Type Adapter Service",
                            String.format("Registered TypeAdapter<%s> -> %s",
                                    targetClass.getSimpleName(), clazz.getSimpleName()));
                    count++;
                } catch (Throwable t) {
                    Logger.error("Type Adapter Service",
                            "Failed to register adapter for " + clazz.getName(), t);
                }
            }

        } catch (Throwable t) {
            Logger.error("Type Adapter Service", "Failed to scan for TypeAdapters", t);
        }

        Logger.info("Type Adapter Service", "Loaded " + count + " TypeAdapters.");
    }

}
