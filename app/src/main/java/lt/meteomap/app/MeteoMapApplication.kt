package lt.meteomap.app

import android.app.Application
import lt.meteomap.app.data.AuthRepository
import lt.meteomap.app.data.MeteoRepository

/** Application-scoped container for repositories shared across Activity recreations. */
class MeteoMapApplication : Application() {
    val authRepository by lazy { AuthRepository() }
    val meteoRepository by lazy {
        MeteoRepository(isUserSignedIn = { authRepository.isSignedIn })
    }
}
