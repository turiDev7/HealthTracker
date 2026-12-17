# Diseño propuesto de HealthTracker

## Alcance
Aplicación Android personal, sin cuenta ni servidor. Registro manual de peso, actividad y tomas. Los datos se guardan en el dispositivo. No ofrece recomendaciones médicas.

## Fases
1. Diseño y aprobación.
2. Proyecto Android, dominio, Room, migraciones y pruebas de reglas.
3. Pantalla diaria y gestión de suplementos, grupos y actividad.
4. Recordatorios, permisos y recuperación de programación.
5. Estadísticas mensuales y navegación por meses.
6. Edición histórica, estados vacíos, accesibilidad y pruebas en dispositivos.

## Pantallas
- **Hoy**: fecha, peso editable, actividad y objetivo opcional, tomas ordenadas por hora y agrupadas cuando proceda. Checks individuales y acción para marcar un grupo con opción de deshacer.
- **Historial**: selector de fecha y registros diarios editables, reutilizando la vista diaria.
- **Progreso**: selector semanal y mensual, gráficos de peso, actividad y adherencia global y por suplemento, con totales y días cumplidos o fallados.
- **Configuración**: suplementos, grupos, horarios, actividad y recordatorios. Altas, edición, desactivación y eliminación con conservación del historial.

## Datos
Las fechas de registro son fechas locales. Los eventos de toma conservan su instante y zona horaria. Las cantidades se almacenan con precisión fija (gramos y metros).

| Entidad | Campos principales |
| --- | --- |
| WeightEntry | fecha única, gramos, fecha de modificación |
| Supplement | id, nombre, activo, fecha de archivo opcional |
| SupplementGroup | id, nombre, orden, activo |
| DoseScheduleVersion | id, suplemento, grupo opcional, hora local, vigencia desde/hasta, activo |
| DailyDose | id, fecha, versión de pauta, nombre y grupo históricos, hora prevista, estado, instante de toma opcional |
| ActivityType | id, nombre, unidad (km inicialmente), objetivo opcional, activo |
| ActivityEntry | tipo, fecha, cantidad, objetivo histórico opcional; único por tipo y fecha |
| ReminderSetting | id, tipo, hora local, activo, referencia opcional |

Una pauta diaria puede tener varias tomas del mismo suplemento a distintas horas. Las versiones con vigencias no solapadas por toma preservan los cambios. Las tomas previstas se materializan idempotentemente por fecha y pauta vigente, incluyendo días sin abrir la app mediante reconstrucción del historial. Los registros históricos se conservan al archivar o eliminar de la vista una configuración. Los cambios ordinarios de pauta rigen desde el día siguiente; las correcciones explícitas de un día son independientes.

Estados de toma: pendiente, tomada y olvidada. Una toma pendiente de un día cerrado cuenta como olvidada, salvo corrección manual. El día actual permanece pendiente hasta su cierre. Los checks permiten corregir estados anteriores.

Los resúmenes mensuales se calculan desde los registros mediante consultas y funciones de dominio, sin tabla duplicada. Cambio de peso entre primera y última medición disponible del mes, mostrando fechas y ausencia de datos suficientes. Kilómetros totales y media por días transcurridos del mes; días cumplidos cuando se alcanza el objetivo histórico. Adherencia = tomas tomadas / tomas previstas de días cerrados. Un día con omisiones contiene al menos una toma olvidada, en general o del suplemento seleccionado. Sin pauta prevista no cuenta como olvido. El día actual se muestra aparte mientras esté abierto.

## Tecnología
- Kotlin, Jetpack Compose y Material 3 para interfaz nativa.
- ViewModel, StateFlow y coroutines para estado; repositorios y casos de uso para reglas comprobables.
- Room sobre SQLite para persistencia transaccional y consultas observables. DataStore para preferencias de interfaz.
- Gradle con Kotlin DSL y catálogo de versiones. Inyección manual mediante contenedor sencillo al inicio.
- AlarmManager para recordatorios visibles. Solicitar permiso de notificaciones cuando proceda y acceso especial a alarmas exactas si se necesita y el usuario lo concede. Usar alarmas inexactas con aviso de posible retraso si falta acceso. Reprogramar tras reinicio, cambios de hora o zona y cambios de configuración. Android puede imponer retrasos y restricciones del fabricante.
- JUnit para reglas, pruebas de Room y pruebas de interfaz en emulador. Versiones compatibles y vigentes se fijarán al iniciar el proyecto.

Referencia de plataforma: https://developer.android.com/develop/background-work/services/alarms

## Primera versión
- Copias JSON exportables y restaurables mediante el selector de archivos de Android.
- Media de actividad sobre días con seguimiento. Hoy se excluye de los fallos hasta su cierre.
- Alarmas exactas con acceso especial opcional; alternativa inexacta si no se concede.

