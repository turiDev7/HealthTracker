# HealthTracker

Aplicación Android personal para registrar peso, actividad en kilómetros y tomas de suplementos. Funciona localmente sin cuenta.

## Uso

- **Diario** permite cambiar de fecha, editar registros y marcar tomas individuales o por grupo.
- **Progreso** muestra semanas de lunes a domingo y meses, con gráficos de peso, kilómetros y adherencia global y por suplemento.
- **Ajustes** permite configurar suplementos, grupos, actividad, objetivo y recordatorios. Las modificaciones de pautas se aplican desde el día siguiente para conservar el historial.
- Exporta periódicamente una copia JSON desde Ajustes y guárdala en un lugar seguro. Restaurar sustituye los datos locales tras confirmación.

Los días cerrados sin completar una toma cuentan como olvidos. Los días sin objetivo de actividad quedan fuera del recuento de cumplidos y fallados. La media de kilómetros incluye los días del periodo con seguimiento, aunque no tengan distancia registrada. Hoy aún puede estar pendiente. El cambio de peso usa la primera y última medición disponible.

## Recordatorios

Concede el permiso de notificaciones desde Ajustes. El acceso especial a alarmas exactas es opcional. Sin él Android puede retrasar los avisos. Las restricciones del fabricante también pueden afectar a la entrega.

## Desarrollo

Abre el proyecto en Android Studio con Android SDK 36.1 y un JDK compatible con Gradle 9.3.1. Desde la raíz:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

El APK de depuración se genera en `app/build/outputs/apk/debug/app-debug.apk`. El mínimo es Android 8 (API 26).
