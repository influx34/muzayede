package tr.muzayede.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import tr.muzayede.data.MuzayedeStore

class MuzayedeViewModel(app: Application) : AndroidViewModel(app) {
    val controller = ArenaController(MuzayedeStore(app), viewModelScope) { Copy(app, it) }
}
