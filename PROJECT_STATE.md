# Estado del proyecto

## Estado actual
- Primera versión Android implementada y compilada. APK de depuración en `app/build/outputs/apk/debug/app-debug.apk`.
- Diario, configuración, progreso semanal y mensual, gráficos y copias JSON disponibles.
- Recordatorios con AlarmManager, permisos opcionales de alarmas exactas y recuperación tras reinicio.

## Arquitectura
- Kotlin, Compose, ViewModel, Room y repositorio local. Historial de pautas versionado.
- Reglas de métricas en `TrackingMetrics.kt`. Las tomas pendientes de días cerrados cuentan como olvidadas.
- Copias manuales mediante el selector de archivos. Restaurar reemplaza los datos tras confirmación.

## Verificación
- `:app:assembleDebug` y `:app:testDebugUnitTest` correctos.
- Instalación y apertura en emulador verificadas. Registro de peso y navegación al progreso comprobados.
- Pendiente validar entregas de notificaciones, restauración y migraciones en dispositivos reales.

## Archivos principales
- `app/src/main/`: interfaz, persistencia, métricas, copias y recordatorios.
- `app/src/test/`: pruebas de métricas.
- `README.md`: uso y compilación. `DESIGN.md`: diseño y decisiones.
