package com.Vetecare.app.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.Vetecare.app.config.RazaApiClient.ConsultaRaza;
import com.Vetecare.app.config.RazaApiClient.InfoRaza;
import com.Vetecare.app.model.Especie;

/** HU-12: conversión de la respuesta de la API y manejo de errores, sin depender de internet. */
class RazaApiClientTests {

    @Test
    void laRespuestaDeLaApiSeConvierteEnLosDatosDeLaFicha() {
        Map<String, Object> respuesta = Map.of(
                "name", "Labrador Retriever",
                "origin", "Canada, USA",
                "temperament", "Kind, Outgoing, Agile",
                "life_span", "10 - 13 years",
                "weight", Map.of("metric", "29 - 36"));

        InfoRaza info = RazaApiClient.aInfoRaza(respuesta, "https://cdn.ejemplo/img.jpg", "TheDogAPI");

        assertThat(info.nombre()).isEqualTo("Labrador Retriever");
        assertThat(info.esperanzaVida()).isEqualTo("10 - 13 años");
        assertThat(info.peso()).isEqualTo("29 - 36 kg");
        assertThat(info.imagenUrl()).isEqualTo("https://cdn.ejemplo/img.jpg");
    }

    @Test
    void lasRazasEnEspanolSeTraducenAlNombreDeLaApi() {
        assertThat(RazaApiClient.traducir("Pastor Alemán")).isEqualTo("German Shepherd");
        assertThat(RazaApiClient.traducir("siamés")).isEqualTo("Siamese");
        assertThat(RazaApiClient.traducir("Beagle")).isEqualTo("Beagle");
    }

    // AC-028 / REQ-VET-035
    @Test
    void siLaApiNoRespondeLaConsultaQuedaComoNoDisponible() {
        RazaApiClient cliente = new RazaApiClient("http://localhost:9/v1", "http://localhost:9/v1", "", "");
        ConsultaRaza consulta = cliente.buscar(Especie.PERRO, "Beagle");
        assertThat(consulta.disponible()).isFalse();
        assertThat(consulta.encontrada()).isFalse();
    }

    @Test
    void noSeConsultaLaApiParaOtrasEspeciesNiMestizos() {
        RazaApiClient cliente = new RazaApiClient("http://localhost:9/v1", "http://localhost:9/v1", "", "");
        assertThat(cliente.buscar(Especie.AVE, "Periquito")).isNull();
        assertThat(cliente.buscar(Especie.GATO, "Mestizo")).isNull();
        assertThat(cliente.buscar(Especie.PERRO, null)).isNull();
    }
}
