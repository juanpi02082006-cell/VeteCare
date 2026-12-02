package com.Vetecare.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

import com.Vetecare.app.model.Mascota;
import com.Vetecare.app.repository.MascotaRepository;
import com.Vetecare.app.repository.ProductoRepository;

/** Pruebas de los criterios de aceptación del Sprint 3 (HU-09 a HU-12). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:vetcaretest;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "vetcare.razas.dog-url=http://localhost:9/v1",
        "vetcare.razas.cat-url=http://localhost:9/v1" })
@AutoConfigureMockMvc
class Sprint3Tests {

    private static final String PROPIETARIO = "carlos.ruiz@correo.com";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private MascotaRepository mascotaRepository;

    // ------------------------------------------------------------------ HU-09 · Tablero SSD

    // AC-024
    @Test
    @WithMockUser(roles = "ADMIN")
    void elTableroMuestraCuantosProductosEstanEnStockCritico() throws Exception {
        int criticos = productoRepository.criticos().size();
        assertThat(criticos).isGreaterThanOrEqualTo(2);
        mvc.perform(get("/tablero"))
            .andExpect(status().isOk())
            .andExpect(model().attribute("totalCriticos", criticos))
            .andExpect(content().string(containsString("graficaMeses")));
    }

    // ------------------------------------------------------------------ HU-10 · Reportes

    // AC-025
    @Test
    @WithMockUser(roles = "ADMIN")
    void elInventarioEnExcelTieneUnaFilaPorProducto() throws Exception {
        byte[] xlsx = mvc.perform(get("/reportes/inventario.xlsx"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith("application/vnd.openxmlformats")))
            .andReturn().getResponse().getContentAsByteArray();

        try (Workbook libro = WorkbookFactory.create(new ByteArrayInputStream(xlsx))) {
            Sheet hoja = libro.getSheetAt(0);
            assertThat(hoja.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Producto");
            assertThat(hoja.getLastRowNum()).isEqualTo((int) productoRepository.count());
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void losReportesEnPdfSeGeneran() throws Exception {
        for (String ruta : new String[] { "/reportes/inventario.pdf", "/reportes/citas.pdf", "/reportes/alertas.pdf",
                "/reportes/alertas.xlsx", "/reportes/citas.xlsx?desde=2026-01-01&hasta=2026-12-31" }) {
            byte[] archivo = mvc.perform(get(ruta))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andReturn().getResponse().getContentAsByteArray();
            assertThat(archivo.length).isGreaterThan(500);
            if (ruta.contains(".pdf")) {
                assertThat(new String(archivo, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
            }
        }
    }

    // ------------------------------------------------------------------ HU-11 · Propietario

    // AC-026
    @Test
    @WithUserDetails(PROPIETARIO)
    void elPropietarioVeSoloSusMascotas() throws Exception {
        mvc.perform(get("/mi-cuenta/mascotas"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(">Max<")))
            .andExpect(content().string(containsString(">Luna<")))
            .andExpect(content().string(not(containsString(">Rocky<"))));
    }

    // AC-027
    @Test
    @WithUserDetails(PROPIETARIO)
    void elPropietarioNoPuedeDescargarElCarnetDeUnaMascotaAjena() throws Exception {
        mvc.perform(get("/mi-cuenta/mascotas/{id}/carnet.pdf", mascota("Rocky").getId()))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails(PROPIETARIO)
    void elCarnetTraeQrHaciaUnaFichaPublicaSinDatosDelPropietario() throws Exception {
        byte[] pdf = mvc.perform(get("/mi-cuenta/mascotas/{id}/carnet.pdf", mascota("Max").getId()))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
            .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        String codigo = mascota("Max").getCodigoPublico();
        assertThat(codigo).isNotBlank();

        mvc.perform(get("/ficha/{codigo}", codigo).with(anonymous()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Max")))
            .andExpect(content().string(not(containsString("Carlos"))))
            .andExpect(content().string(not(containsString("3001234567"))));
    }

    @Test
    void unaFichaPublicaInexistenteDevuelve404() throws Exception {
        mvc.perform(get("/ficha/no-existe")).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ HU-12 · Razas

    // AC-028
    @Test
    @WithUserDetails("veterinario@vetcare.com")
    void siLaApiDeRazasNoRespondeElHistorialCargaIgual() throws Exception {
        mvc.perform(get("/consultas/historial/{id}", mascota("Max").getId()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Información de raza no disponible")))
            .andExpect(content().string(containsString("Rabia")));
    }

    // ------------------------------------------------------------------ Acceso y pantallas

    @Test
    @WithMockUser(roles = "RECEPCIONISTA")
    void laRecepcionistaNoEntraAlTableroNiALosReportes() throws Exception {
        mvc.perform(get("/tablero")).andExpect(status().isForbidden());
        mvc.perform(get("/reportes/inventario.xlsx")).andExpect(status().isForbidden());
        mvc.perform(get("/mi-cuenta/mascotas")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void pantallasDelAdministradorCargan() throws Exception {
        for (String ruta : new String[] { "/", "/tablero", "/reportes" }) {
            mvc.perform(get(ruta)).andExpect(status().isOk());
        }
    }

    @Test
    @WithUserDetails(PROPIETARIO)
    void pantallasDelPropietarioCargan() throws Exception {
        for (String ruta : new String[] { "/", "/mi-cuenta/mascotas", "/mi-cuenta/citas" }) {
            mvc.perform(get(ruta)).andExpect(status().isOk());
        }
    }

    @Test
    @WithUserDetails("veterinario@vetcare.com")
    void elBuscadorDeRazasCarga() throws Exception {
        mvc.perform(get("/razas")).andExpect(status().isOk());
        mvc.perform(get("/razas").param("especie", "GATO").param("raza", "Siamés"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Información de raza no disponible")));
    }

    private Mascota mascota(String nombre) {
        return mascotaRepository.findAllByOrderByNombreAsc().stream()
                .filter(m -> m.getNombre().equals(nombre)).findFirst().orElseThrow();
    }
}
