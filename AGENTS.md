# Proyecto

## Arquitectura
- Repositorio remoto: [HealthTracker](https://github.com/turiDev7/HealthTracker). Vacío al consultar; stack y estructura sin definir.
- Contexto operativo y estado: `PROJECT_STATE.md`.

## Reglas obligatorias
1. Al iniciar cada conversación, lee primero `AGENTS.md` y `PROJECT_STATE.md`, antes de cualquier otra acción o lectura.
2. Lee solo los archivos estrictamente necesarios. Modifica únicamente las funciones o bloques afectados; evita reescribir archivos completos.
3. Antes de terminar cualquier tarea, actualiza `PROJECT_STATE.md` con lo implementado, las decisiones o cambios de arquitectura y los archivos modificados.
4. Mantén ambos documentos concisos, claros y estructurados para minimizar tokens.
5. Haz commits de cada cambio relevante con mensajes en inglés y publícalos en el repositorio remoto.
