# Documentación del proyecto

Versiones vigentes al 17 de diciembre de 2026 (semana 9). Los documentos se versionan en PDF; el código y su estado técnico están en el [README](../README.md) y en [ARQUITECTURA.md](../ARQUITECTURA.md).

## Documentos

| Documento | Versión | Contenido |
|---|---|---|
| [Desarrollo del proyecto (S1)](semana-9/Desarrollo_proyecto_grupo19_S1_v3.pdf) | v3 | Descripción, fundamentación, mercado objetivo y objetivos OE1–OE5 |
| [Propuesta del proyecto](semana-9/EX1_S2_PropuestaProyecto_Grupo19_v3.pdf) | v3 | Requisitos F01–F09 (F08 retirada), arquitectura, datos y tecnologías |
| [Plan de trabajo (S3)](semana-9/TSY2201_EXP1_S3_PlanDeTrabajo_Grupo19_v3.pdf) | v3 | Tareas T01–T30 con recursos, responsables y observaciones |
| [Plan de Gestión de Calidad](semana-9/EX1_S2_PlanDeGestionDeCalidad_Grupo19_v3.pdf) | v3 | Estándares, indicadores y mediciones del 17-12-2026 |
| [Plan de Pruebas](semana-9/EX1_S2_PlanDePruebas_Grupo19_v3.pdf) | v3 | Estrategia y 45 casos de prueba |
| [Plan de Gestión de Riesgos](semana-9/EX1_S2_PlanGestionRiesgos_Grupo19_v3.pdf) | v3 | Registro de riesgos y riesgos materializados |
| [Plan de Comunicaciones](semana-9/EX1_S2_PlanComunicaciones_Grupo19_v3.pdf) | v3 | Interesados, canales y flujo de información |
| [Registro de cambios, defectos y evidencias](semana-9/EX1_S9_RegistroCambiosEvidencias_Grupo19.pdf) | v1.1 | Cambios CC-01…CC-09 con su motivo, defectos DEF-01…DEF-08 y regresión |
| [Matriz de casos ejecutados en producción](semana-9/EX1_S9_MatrizCasosProduccion_Grupo19.pdf) | v1.0 | Los 45 casos con resultado esperado, obtenido, estado y evidencia |

## Estado de las pruebas (17-12-2026)

- **Matriz en producción** (versión `ea93c37`): 38 aprobados, 1 modificado (CP-INT-03, correo simulado), 1 fallido (CP-ADM-07 → DEF-08) y 5 no ejecutados (requieren personas, celulares reales o la etapa de rendimiento). Suite de humo: 22 de 22.
- **Regresión de documentos** (DEF-02): 23 de 23, incluida la descarga con Amazon S3 no disponible.
- **Pruebas automatizadas**: 41 pruebas JUnit 5, todas aprobadas; cobertura de líneas del backend 86,9 % (JaCoCo).

## Defectos abiertos

| ID | Severidad | Descripción |
|---|---|---|
| DEF-03 | Media | 503 al crear una reserva cuando catalogo-service está suspendido (plan gratuito de Render) |
| DEF-04 | Media | El conductor puede iniciar un viaje antes de su fecha y hora programadas |
| DEF-07 | Baja | 503 ocasional al validar al conductor con flota-service durante la asignación |
| DEF-08 | Media | Las tarifas aceptan $0 en tarifa base y valor por km |
