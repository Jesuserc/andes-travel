package com.example.demo.service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/** Limitador simple en memoria: máximo N peticiones por ventana de tiempo para cada clave (IP). */
@Component
public class RateLimiter {

    private final Map<String, Deque<Long>> golpes = new ConcurrentHashMap<>();

    public boolean permitir(String clave, int maximo, long ventanaMs) {
        if (golpes.size() > 10_000) {
            golpes.clear(); // evita crecimiento ilimitado
        }
        long ahora = System.currentTimeMillis();
        Deque<Long> cola = golpes.computeIfAbsent(clave, k -> new ArrayDeque<>());
        synchronized (cola) {
            while (!cola.isEmpty() && ahora - cola.peekFirst() > ventanaMs) {
                cola.pollFirst();
            }
            if (cola.size() >= maximo) {
                return false;
            }
            cola.addLast(ahora);
            return true;
        }
    }
}
