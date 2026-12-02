package com.Vetecare.app.config;

import java.net.http.HttpClient;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.Vetecare.app.model.Especie;

/**
 * HU-12: consulta información e imagen de razas en TheDogAPI y TheCatAPI.
 * La API es complementaria: si falla o tarda más de 5 segundos, la ficha se muestra sin esta sección
 * (REQ-VET-035). Las respuestas exitosas se guardan en memoria para no repetir llamadas.
 */
@Component
public class RazaApiClient {

    private static final Logger log = LoggerFactory.getLogger(RazaApiClient.class);
    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(5);

    /** Razas escritas en español → nombre en inglés que usan las APIs. */
    private static final Map<String, String> TRADUCCIONES = Map.ofEntries(
            Map.entry("pastor aleman", "German Shepherd"),
            Map.entry("pastor belga", "Belgian Malinois"),
            Map.entry("bulldog frances", "French Bulldog"),
            Map.entry("bulldog ingles", "English Bulldog"),
            Map.entry("labrador", "Labrador Retriever"),
            Map.entry("golden", "Golden Retriever"),
            Map.entry("caniche", "Poodle"),
            Map.entry("salchicha", "Dachshund"),
            Map.entry("perro salchicha", "Dachshund"),
            Map.entry("husky siberiano", "Siberian Husky"),
            Map.entry("husky", "Siberian Husky"),
            Map.entry("dalmata", "Dalmatian"),
            Map.entry("schnauzer", "Miniature Schnauzer"),
            Map.entry("san bernardo", "Saint Bernard"),
            Map.entry("pinscher", "Miniature Pinscher"),
            Map.entry("siames", "Siamese"),
            Map.entry("persa", "Persian"),
            Map.entry("angora", "Turkish Angora"),
            Map.entry("angora turco", "Turkish Angora"),
            Map.entry("azul ruso", "Russian Blue"),
            Map.entry("bengali", "Bengal"),
            Map.entry("esfinge", "Sphynx"),
            Map.entry("sphynx", "Sphynx"));

    /** Datos de la raza que se muestran en la ficha. */
    public record InfoRaza(String nombre, String origen, String temperamento, String esperanzaVida, String peso,
            String imagenUrl, String fuente) {
    }

    /** Resultado de una consulta: disponible = la API respondió; info = null si no encontró la raza. */
    public record ConsultaRaza(String razaBuscada, InfoRaza info, boolean disponible) {
        public boolean encontrada() {
            return info != null;
        }
    }

    private final RestClient perros;
    private final RestClient gatos;
    private final boolean conClavePerros;
    private final boolean conClaveGatos;
    private final Map<String, ConsultaRaza> cache = new ConcurrentHashMap<>();

    /** Espera máxima de la petición del usuario, pase lo que pase con la red. */
    private static final Duration ESPERA_TOTAL = Duration.ofSeconds(6);
    /** Tiempo sin consultar la API después de una falla. */
    private static final Duration PAUSA_TRAS_FALLA = Duration.ofMinutes(5);
    /** Como mucho 2 consultas a la vez y 2 en espera; el resto responde "no disponible" al instante. */
    private final ExecutorService ejecutor = new ThreadPoolExecutor(2, 2, 60, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2), r -> {
                Thread hilo = new Thread(r, "api-razas");
                hilo.setDaemon(true);
                return hilo;
            });
    private volatile Instant pausadaHasta = Instant.EPOCH;

    public RazaApiClient(@Value("${vetcare.razas.dog-url:https://api.thedogapi.com/v1}") String urlPerros,
            @Value("${vetcare.razas.cat-url:https://api.thecatapi.com/v1}") String urlGatos,
            @Value("${DOG_API_KEY:}") String clavePerros,
            @Value("${CAT_API_KEY:}") String claveGatos) {
        // Cliente HTTP de Java: el tiempo máximo cubre la petición completa (conexión, envío y respuesta)
        HttpClient http = HttpClient.newBuilder().connectTimeout(TIEMPO_MAXIMO).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(TIEMPO_MAXIMO);
        this.perros = cliente(urlPerros, clavePerros, fabrica);
        this.gatos = cliente(urlGatos, claveGatos, fabrica);
        this.conClavePerros = !clavePerros.isBlank();
        this.conClaveGatos = !claveGatos.isBlank();
        if (!conClavePerros || !conClaveGatos) {
            log.info("API de razas sin clave (DOG_API_KEY: {}, CAT_API_KEY: {}): esas consultas se omiten",
                    conClavePerros ? "sí" : "no", conClaveGatos ? "sí" : "no");
        }
    }

    private static RestClient cliente(String url, String clave, JdkClientHttpRequestFactory fabrica) {
        return RestClient.builder()
                .baseUrl(url)
                .requestFactory(fabrica)
                .defaultHeaders(h -> {
                    if (!clave.isBlank()) {
                        h.set("x-api-key", clave);
                    }
                })
                .build();
    }

    /**
     * Busca la raza de un perro o un gato. Devuelve null si no aplica (otra especie o sin raza registrada).
     */
    public ConsultaRaza buscar(Especie especie, String raza) {
        if (raza == null || raza.isBlank() || (especie != Especie.PERRO && especie != Especie.GATO)
                || normalizar(raza).startsWith("mestiz") || normalizar(raza).startsWith("criollo")) {
            return null;
        }
        // TheDogAPI y TheCatAPI exigen clave: sin ella responden 403, así que ni se intenta la llamada
        if (especie == Especie.PERRO ? !conClavePerros : !conClaveGatos) {
            return new ConsultaRaza(raza, null, false);
        }
        String clave = especie + "|" + normalizar(raza);
        ConsultaRaza guardada = cache.get(clave);
        if (guardada != null) {
            return guardada;
        }
        // Tras una falla la API se deja de consultar un rato: así no se acumulan peticiones colgadas
        if (Instant.now().isBefore(pausadaHasta)) {
            return new ConsultaRaza(raza, null, false);
        }

        // La llamada corre en su propio hilo: la petición del usuario espera como máximo ESPERA_TOTAL
        Future<ConsultaRaza> tarea;
        try {
            tarea = ejecutor.submit(() -> consultar(especie, raza, clave));
        } catch (RejectedExecutionException e) {
            return new ConsultaRaza(raza, null, false); // ya hay consultas en curso: no se encolan más
        }
        try {
            return tarea.get(ESPERA_TOTAL.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            tarea.cancel(true);
            pausar("tardó más de " + ESPERA_TOTAL.toSeconds() + " s");
        } catch (ExecutionException e) {
            pausar(String.valueOf(e.getCause().getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return new ConsultaRaza(raza, null, false);
    }

    /** Llamada real a la API. Las respuestas correctas quedan en caché; los errores los maneja buscar(). */
    private ConsultaRaza consultar(Especie especie, String raza, String clave) {
        RestClient cliente = especie == Especie.PERRO ? perros : gatos;
        String termino = traducir(raza);
        List<Map<String, Object>> resultados = cliente.get()
                .uri(u -> u.path("/breeds/search").queryParam("q", termino).build())
                .retrieve()
                .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        Map<String, Object> elegido = elegir(resultados, termino);
        InfoRaza info = elegido == null ? null
                : aInfoRaza(elegido, imagen(cliente, elegido.get("reference_image_id")),
                        especie == Especie.PERRO ? "TheDogAPI" : "TheCatAPI");
        ConsultaRaza consulta = new ConsultaRaza(raza, info, true);
        cache.put(clave, consulta);
        return consulta;
    }

    private void pausar(String motivo) {
        pausadaHasta = Instant.now().plus(PAUSA_TRAS_FALLA);
        log.warn("API de razas no disponible ({}): se pausa {} min", motivo, PAUSA_TRAS_FALLA.toMinutes());
    }

    @PreDestroy
    void cerrar() {
        ejecutor.shutdownNow();
    }

    /** Prefiere el resultado con el nombre exacto; si no hay, el primero. */
    private static Map<String, Object> elegir(List<Map<String, Object>> resultados, String termino) {
        if (resultados == null || resultados.isEmpty()) {
            return null;
        }
        return resultados.stream()
                .filter(r -> termino.equalsIgnoreCase(String.valueOf(r.get("name"))))
                .findFirst()
                .orElse(resultados.get(0));
    }

    /** La imagen es opcional: si falla, la ficha se muestra sin ella. */
    private static String imagen(RestClient cliente, Object idImagen) {
        if (idImagen == null) {
            return null;
        }
        try {
            Map<String, Object> imagen = cliente.get().uri("/images/{id}", idImagen).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {
                    });
            return imagen == null ? null : texto(imagen.get("url"));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Convierte la respuesta de la API (JSON como mapa) en los datos de la ficha. */
    static InfoRaza aInfoRaza(Map<String, Object> raza, String imagenUrl, String fuente) {
        String peso = null;
        if (raza.get("weight") instanceof Map<?, ?> pesoApi && texto(pesoApi.get("metric")) != null) {
            peso = texto(pesoApi.get("metric")) + " kg";
        }
        String vida = texto(raza.get("life_span"));
        if (vida != null) {
            vida = vida.replace("years", "").replace("year", "").trim() + " años";
        }
        return new InfoRaza(texto(raza.get("name")), texto(raza.get("origin")), texto(raza.get("temperament")),
                vida, peso, imagenUrl, fuente);
    }

    /** "Pastor Alemán" → "German Shepherd"; si no está en la lista, se busca tal cual. */
    static String traducir(String raza) {
        return TRADUCCIONES.getOrDefault(normalizar(raza), raza.trim());
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto.trim().toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private static String texto(Object valor) {
        return valor == null || valor.toString().isBlank() ? null : valor.toString();
    }
}
