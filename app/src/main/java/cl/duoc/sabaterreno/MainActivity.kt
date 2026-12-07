package cl.duoc.sabaterreno

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import cl.duoc.sabaterreno.data.local.SabaDatabase
import cl.duoc.sabaterreno.data.local.AjustesStore
import cl.duoc.sabaterreno.data.local.SesionStore
import cl.duoc.sabaterreno.data.remote.DescubridorServicios
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.ui.SabaApp
import cl.duoc.sabaterreno.ui.theme.SabaTerrenoTheme

/**
 * Hereda de FragmentActivity porque BiometricPrompt lo exige para poder
 * mostrar su diálogo sobre la pantalla actual.
 */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // El repositorio se arma con los clientes HTTP reales de los
        // microservicios y de la API externa; en las pruebas se le pasan dobles.
        val repo = SabaRepository.deProduccion(SabaDatabase.obtener(applicationContext))
        val store = SesionStore(applicationContext)
        // Para encontrar el servidor solo en la red, o recordar el que se
        // haya escrito a mano.
        val ajustes = AjustesStore(applicationContext)
        val descubridor = DescubridorServicios(applicationContext)
        setContent {
            SabaTerrenoTheme {
                SabaApp(repo, store, ajustes, descubridor)
            }
        }
    }
}
