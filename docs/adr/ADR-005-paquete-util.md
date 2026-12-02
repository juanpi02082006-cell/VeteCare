# ADR-005: Paquete `util` para generar Excel, PDF y QR

**Estado:** aceptada · **Fecha:** 2026-12-01

## Contexto
El Sprint 3 exporta reportes a Excel (Apache POI) y PDF (OpenPDF) y genera un carnet con código QR (ZXing).
Ese código de formato es largo; dentro de los controladores los haría difíciles de leer. El curso prohíbe una capa Service.

## Decisión
- La clase `util/Documentos` tiene métodos estáticos **genéricos**: tabla → Excel, tabla → PDF, carnet → PDF y texto → QR.
- No accede a repositorios ni aplica reglas de negocio: recibe encabezados y filas ya armados.
- Los controladores (`ReporteController`, `MiCuentaController`) siguen consultando los repositorios, decidiendo qué datos
  van en cada reporte y devolviendo la respuesta, como exige ADR-001.

## Consecuencias
- Se respeta la arquitectura sin capa Service: `util` es formato, no lógica de negocio.
- Un reporte nuevo solo necesita armar sus filas en el controlador y llamar a `Documentos.excel` o `Documentos.pdfTabla`.
