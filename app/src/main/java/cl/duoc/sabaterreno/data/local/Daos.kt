package cl.duoc.sabaterreno.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UsuarioDao {
    @Query("SELECT * FROM usuarios WHERE rut = :rut LIMIT 1")
    suspend fun porRut(rut: String): UsuarioEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(usuarios: List<UsuarioEntity>)

    @Query("SELECT COUNT(*) FROM usuarios")
    suspend fun total(): Int

    /** Alta de una cuenta nueva. Aborta si el RUT ya existe. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarUno(usuario: UsuarioEntity)

    /** Cambios de perfil y de contraseña. */
    @Update
    suspend fun actualizar(usuario: UsuarioEntity)
}

@Dao
interface ParkingDao {
    @Query("SELECT * FROM parkings ORDER BY nombre")
    fun todos(): Flow<List<ParkingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(parkings: List<ParkingEntity>)

    @Query("DELETE FROM parkings")
    suspend fun borrarTodos()

    /**
     * Deja la caché igual a lo que entregó el microservicio. Va en una
     * transacción para que la pantalla nunca vea la tabla a medio llenar.
     */
    @Transaction
    suspend fun reemplazar(parkings: List<ParkingEntity>) {
        borrarTodos()
        insertar(parkings)
    }
}

@Dao
interface TicketDao {
    @Query("SELECT * FROM tickets ORDER BY creado DESC")
    fun todos(): Flow<List<TicketEntity>>

    @Query("SELECT * FROM tickets WHERE parkingId = :parkingId ORDER BY creado DESC")
    fun porParking(parkingId: String): Flow<List<TicketEntity>>

    @Query("SELECT * FROM tickets WHERE id = :id LIMIT 1")
    fun porId(id: String): Flow<TicketEntity?>

    @Query("SELECT * FROM eventos WHERE ticketId = :id ORDER BY instante ASC")
    fun eventosDe(id: String): Flow<List<EventoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(ticket: TicketEntity)

    @Update
    suspend fun actualizar(ticket: TicketEntity)

    @Insert
    suspend fun insertarEvento(evento: EventoEntity)

    @Query("SELECT COUNT(*) FROM tickets")
    suspend fun total(): Int

    @Query("SELECT MAX(CAST(SUBSTR(id, 10) AS INTEGER)) FROM tickets")
    suspend fun ultimoCorrelativo(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarTodos(tickets: List<TicketEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarEventos(eventos: List<EventoEntity>)

    @Query("DELETE FROM tickets WHERE id = :id")
    suspend fun borrarPorId(id: String)

    @Query("DELETE FROM tickets")
    suspend fun borrarTodos()

    @Query("DELETE FROM eventos WHERE ticketId = :ticketId")
    suspend fun borrarEventosDe(ticketId: String)

    /**
     * Reemplaza la caché completa de incidencias con lo que respondió el
     * microservicio. Los tickets se insertan antes que los eventos porque la
     * clave foránea de `eventos` exige que el ticket exista.
     */
    @Transaction
    suspend fun reemplazar(tickets: List<TicketEntity>, eventos: List<EventoEntity>) {
        borrarTodos()
        insertarTodos(tickets)
        insertarEventos(eventos)
    }

    /** Guarda un ticket y su historial tal como los devolvió el servicio. */
    @Transaction
    suspend fun guardarConEventos(ticket: TicketEntity, eventos: List<EventoEntity>) {
        insertar(ticket)
        borrarEventosDe(ticket.id)
        insertarEventos(eventos)
    }
}

@Dao
interface MantencionDao {
    @Query("SELECT * FROM mantenciones WHERE parkingId = :parkingId ORDER BY instante DESC")
    fun porParking(parkingId: String): Flow<List<MantencionEntity>>

    /** Todas las pautas de la red: alimenta el reporte de supervisión. */
    @Query("SELECT * FROM mantenciones ORDER BY instante DESC")
    fun todas(): Flow<List<MantencionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(mantencion: MantencionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarTodas(mantenciones: List<MantencionEntity>)

    @Query("DELETE FROM mantenciones WHERE parkingId = :parkingId")
    suspend fun borrarDe(parkingId: String)

    @Query("DELETE FROM mantenciones WHERE id = :id")
    suspend fun borrarPorId(id: Long)

    @Transaction
    suspend fun reemplazarDe(parkingId: String, mantenciones: List<MantencionEntity>) {
        borrarDe(parkingId)
        insertarTodas(mantenciones)
    }
}

@Dao
interface RondaDao {
    @Query("SELECT * FROM rondas WHERE parkingId = :parkingId ORDER BY instante DESC")
    fun porParking(parkingId: String): Flow<List<RondaEntity>>

    /** Todas las rondas de la red: alimenta el reporte de supervisión. */
    @Query("SELECT * FROM rondas ORDER BY instante DESC")
    fun todas(): Flow<List<RondaEntity>>

    @Query("SELECT * FROM rondas WHERE parkingId = :parkingId ORDER BY instante DESC LIMIT 1")
    fun ultima(parkingId: String): Flow<RondaEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(ronda: RondaEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarTodas(rondas: List<RondaEntity>)

    @Query("DELETE FROM rondas WHERE parkingId = :parkingId")
    suspend fun borrarDe(parkingId: String)

    @Query("DELETE FROM rondas WHERE id = :id")
    suspend fun borrarPorId(id: Long)

    @Transaction
    suspend fun reemplazarDe(parkingId: String, rondas: List<RondaEntity>) {
        borrarDe(parkingId)
        insertarTodas(rondas)
    }
}

@Dao
interface AgendaDao {
    @Query("SELECT * FROM agenda WHERE parkingId = :parkingId ORDER BY inicio")
    fun porParking(parkingId: String): Flow<List<AgendaEntity>>

    @Query("SELECT * FROM agenda ORDER BY inicio")
    fun todas(): Flow<List<AgendaEntity>>

    @Query("SELECT * FROM agenda WHERE id = :id LIMIT 1")
    fun porId(id: Long): Flow<AgendaEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(entrada: AgendaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertarTodas(entradas: List<AgendaEntity>)

    @Query("DELETE FROM agenda")
    suspend fun borrarTodas()

    @Query("DELETE FROM agenda WHERE id = :id")
    suspend fun borrarPorId(id: Long)

    /** Deja la caché igual a lo que entregó el servicio, sin pasos intermedios visibles. */
    @Transaction
    suspend fun reemplazarTodas(entradas: List<AgendaEntity>) {
        borrarTodas()
        insertarTodas(entradas)
    }
}
