package cl.duoc.sabaterreno.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UsuarioEntity::class,
        ParkingEntity::class,
        TicketEntity::class,
        EventoEntity::class,
        MantencionEntity::class,
        RondaEntity::class,
        AgendaEntity::class
    ],
    version = 5,
    exportSchema = false
)
@TypeConverters(Convertidores::class)
abstract class SabaDatabase : RoomDatabase() {

    abstract fun usuarios(): UsuarioDao
    abstract fun parkings(): ParkingDao
    abstract fun tickets(): TicketDao
    abstract fun mantenciones(): MantencionDao
    abstract fun rondas(): RondaDao
    abstract fun agenda(): AgendaDao

    companion object {
        /**
         * La versión 2 suma la tabla de rondas de turno. Se migra creándola en
         * vez de recrear la base, para no perder los tickets ya registrados en
         * el dispositivo.
         */
        private val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS rondas (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        parkingId TEXT NOT NULL,
                        autor TEXT NOT NULL,
                        instante INTEGER NOT NULL,
                        resultados TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rondas_parkingId ON rondas (parkingId)")
            }
        }

        /**
         * La versión 3 agrega las coordenadas del parking, que llegan desde el
         * microservicio de operaciones y alimentan la consulta de clima a la
         * API externa. Se migra agregando las columnas con valor por defecto,
         * para no borrar los tickets ya registrados en el dispositivo.
         */
        private val MIGRACION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE parkings ADD COLUMN latitud REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE parkings ADD COLUMN longitud REAL NOT NULL DEFAULT 0.0")
            }
        }

        /**
         * La versión 4 suma la agenda (mantenciones programadas y eventos) y
         * la asignación de incidencias. Se migra creando la tabla y agregando
         * la columna, sin tocar los tickets que ya están en el dispositivo.
         */
        private val MIGRACION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tickets ADD COLUMN asignadoA TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS agenda (
                        id INTEGER PRIMARY KEY NOT NULL,
                        parkingId TEXT NOT NULL,
                        tipo TEXT NOT NULL,
                        titulo TEXT NOT NULL,
                        detalle TEXT NOT NULL,
                        inicio INTEGER NOT NULL,
                        duracionMin INTEGER NOT NULL,
                        responsable TEXT NOT NULL,
                        repeticion TEXT NOT NULL,
                        impacto TEXT NOT NULL,
                        completada INTEGER NOT NULL,
                        checklist TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_agenda_parkingId ON agenda (parkingId)")
            }
        }

        /**
         * Pregunta de seguridad para recuperar la contraseña.
         *
         * Las cuentas que ya existían en el teléfono no tenían ninguna, así
         * que la migración les deja la pregunta por defecto y la respuesta de
         * los perfiles de ejemplo. El hash viene escrito literal porque una
         * migración es SQL: no puede llamar al código de la app.
         */
        private val MIGRACION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE usuarios ADD COLUMN preguntaSeguridad TEXT NOT NULL " +
                        "DEFAULT '${Semilla.PREGUNTA_POR_DEFECTO}'"
                )
                db.execSQL(
                    "ALTER TABLE usuarios ADD COLUMN respuestaHash TEXT NOT NULL " +
                        "DEFAULT '${Semilla.RESPUESTA_DEMO_HASH}'"
                )
            }
        }

        @Volatile private var instancia: SabaDatabase? = null

        fun obtener(context: Context): SabaDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    context.applicationContext,
                    SabaDatabase::class.java,
                    "saba-terreno.db"
                ).addMigrations(MIGRACION_1_2, MIGRACION_2_3, MIGRACION_3_4, MIGRACION_4_5)
                    .build()
                    .also { instancia = it }
            }
    }
}
