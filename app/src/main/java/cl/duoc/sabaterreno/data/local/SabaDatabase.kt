package cl.duoc.sabaterreno.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        UsuarioEntity::class,
        ParkingEntity::class,
        TicketEntity::class,
        EventoEntity::class,
        MantencionEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Convertidores::class)
abstract class SabaDatabase : RoomDatabase() {

    abstract fun usuarios(): UsuarioDao
    abstract fun parkings(): ParkingDao
    abstract fun tickets(): TicketDao
    abstract fun mantenciones(): MantencionDao

    companion object {
        @Volatile private var instancia: SabaDatabase? = null

        fun obtener(context: Context): SabaDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    context.applicationContext,
                    SabaDatabase::class.java,
                    "saba-terreno.db"
                ).build().also { instancia = it }
            }
    }
}
