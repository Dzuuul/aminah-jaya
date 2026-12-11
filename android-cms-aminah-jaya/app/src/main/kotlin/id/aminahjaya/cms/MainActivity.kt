package id.aminahjaya.cms

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import id.aminahjaya.cms.data.Api
import id.aminahjaya.cms.data.Session
import id.aminahjaya.cms.ui.CmsApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light system-bar icons over the green canvas.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val session = Session(applicationContext)
        val api = Api(token = { session.token }, onSessionExpired = { session.end(Api.SESSION_ENDED) })
        setContent { CmsApp(session, api) }
    }
}
