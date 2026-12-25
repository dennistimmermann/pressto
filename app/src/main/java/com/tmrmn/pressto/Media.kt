package com.tmrmn.pressto

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent

// Media keys, a button's preferred app, and the song for Side Note.

// Android tells what is playing only to apps with notification access, which needs such a service. It gets no notifications: the
// manifest turns off every kind.
class Listener:NotificationListenerService()

private val Context.listener get() = ComponentName(this,Listener::class.java)
fun Context.access() = getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener)
fun Context.openAccess() = startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,listener.flattenToString()))

// Side Note shows the song after a media action, once Pressto has access.
fun Context.song() = prefs.getBoolean("song",true) && access()

// The app a media action starts when nothing plays, or null; one no longer installed counts as none.
fun Context.preferred(t:Trigger) = prefs.getString(t.app,null)?.takeIf { action(t).starts && receiver(it)!=null }

// What a player app gets media keys with while it is closed.
private val button = Intent(Intent.ACTION_MEDIA_BUTTON)
// The apps to pick from. Many more take media keys, so only music apps and those that play what a search asks for: every app that
// plays by voice, such as podcasts and videos, declares that.
fun Context.players() = listOf(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH),Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC))
    .flatMap { packageManager.queryIntentActivities(it,0) }.map { it.activityInfo.packageName }.filter { receiver(it)!=null }.toSet()
private fun Context.receiver(pkg:String) = packageManager.queryBroadcastReceivers(Intent(button).setPackage(pkg),0).firstOrNull()?.activityInfo?.let { ComponentName(pkg,it.name) }

class Media(private val c:Context, private val note:(Line)->Unit) {
    // In ms.
    private companion object {
        const val again=3000L   // to the second play for a preferred app; Spotify takes 2 s to start
        const val hold=10000L   // how long a starting app stays connected, and its song is waited for
        const val change=3000L  // how long a skip's song is waited for
        const val restart=1000L // how long previous has to lead to another song
        const val look=200L     // between looks for the song
    }
    private val handler=Handler(Looper.getMainLooper())
    private val audio=c.getSystemService(AudioManager::class.java)
    private val sessions=c.getSystemService(MediaSessionManager::class.java)
    private var connection:ServiceConnection?=null

    // Whether an action will play (or pause), null for any other; for play / pause without access only sound tells.
    fun plays(a:Action) = when(a) {
        Action.PlayPause -> !(current()?.playing ?: audio.isMusicActive)
        Action.Play -> true
        Action.Pause -> false
        else -> null
    }

    // Whatever plays gets the key. With a preferred app, silence means play: a paused player (seen only with access) resumes, else
    // the app starts.
    fun press(a:Action, app:String?) {
        val now=current()
        val starts=app!=null && !audio.isMusicActive && now==null
        val resumes=app!=null && now!=null && !now.playing
        // What it will be, not what the player still says; a skip leaves that to the player.
        val playing=if(starts || resumes) true else plays(a)
        // A skip shows the song it leads to, anything else the one it is about.
        val before=now?.takeIf { playing==null }?.line()?.text
        if(starts) start(app!!)
        else if(resumes) now!!.transportControls.play()
        else for(k in edges) audio.dispatchMediaKeyEvent(KeyEvent(k,a.media))

        if(!c.sideNote() || !c.song()) return
        follow(before,starts,playing,SystemClock.uptimeMillis()+if(starts) hold else change)
        // Previous may only have restarted the song.
        if(a==Action.PreviousTrack && before!=null) handler.postDelayed({ current()?.line()?.let { if(it.text==before) note(it) } },restart)
    }

    // Android lets a closed app start playing only while an app that may do so itself, as Pressto's service, is connected to it.
    private fun start(app:String) {
        val target=c.receiver(app) ?: return
        fun play() = edges.forEach { c.sendBroadcast(Intent(button).setComponent(target).putExtra(Intent.EXTRA_KEY_EVENT,KeyEvent(it,KeyEvent.KEYCODE_MEDIA_PLAY)).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)) }
        val link=object:ServiceConnection {
            override fun onServiceConnected(n:ComponentName, b:IBinder) = play()
            override fun onNullBinding(n:ComponentName) = play()
            override fun onServiceDisconnected(n:ComponentName) {}
        }
        val service=c.packageManager.queryIntentServices(Intent(browser).setPackage(app),0).firstOrNull()?.serviceInfo
        // Even a failed bind has to be undone.
        if(service!=null) connection=link
        if(service==null || !runCatching { c.bindService(Intent(browser).setComponent(ComponentName(app,service.name)),link,Context.BIND_AUTO_CREATE) }.getOrDefault(false)) play()
        // The first one may only wake it.
        handler.postDelayed({ if(!audio.isMusicActive) play() },again)
        handler.postDelayed(::release,hold)
    }

    // Shows the song once it is another than before, and again when its cover or length comes later.
    private fun follow(before:String?, starts:Boolean, playing:Boolean?, until:Long, shown:Line?=null) {
        val song=current()?.takeIf { !starts || it.playing }?.line(playing)?.takeIf { it.text!=before }
        val new=song!=null && (song.text!=shown?.text || song.playing!=shown.playing || song.length!=shown.length || song.cover!=null && shown.cover?.sameAs(song.cover)!=true)
        if(new) note(song!!)
        if(SystemClock.uptimeMillis()<until) handler.postDelayed({ follow(before,starts,playing,until,if(new) song else shown) },look)
    }

    // The player that plays, else one that is paused.
    private fun current():MediaController? {
        val all=if(c.access()) runCatching { sessions.getActiveSessions(c.listener) }.getOrDefault(emptyList()) else emptyList()
        return all.firstOrNull { it.playing } ?: all.firstOrNull { it.playbackState?.state==PlaybackState.STATE_PAUSED }
    }
    private val MediaController.playing get() = playbackState?.isActive==true

    private fun MediaController.line(playing:Boolean?=null):Line? {
        val m=metadata ?: return null
        fun text(vararg keys:String) = keys.firstNotNullOfOrNull { m.getString(it)?.ifBlank { null } }
        val title=text(MediaMetadata.METADATA_KEY_TITLE,MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val artist=text(MediaMetadata.METADATA_KEY_ARTIST,MediaMetadata.METADATA_KEY_ALBUM_ARTIST,MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val cover=listOf(MediaMetadata.METADATA_KEY_ALBUM_ART,MediaMetadata.METADATA_KEY_ART,MediaMetadata.METADATA_KEY_DISPLAY_ICON).firstNotNullOfOrNull { m.getBitmap(it) }
        return Line(title,artist,playing ?: this.playing,cover,m.getLong(MediaMetadata.METADATA_KEY_DURATION)) {
            val s=playbackState
            if(s==null) 0 else s.position+if(s.state==PlaybackState.STATE_PLAYING) ((SystemClock.elapsedRealtime()-s.lastPositionUpdateTime)*s.playbackSpeed).toLong() else 0
        }
    }

    fun now() = current()?.line()

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        release()
    }

    private fun release() {
        connection?.let { runCatching { c.unbindService(it) } }
        connection=null
    }
}

private val edges = listOf(KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP)
private const val browser = "android.media.browse.MediaBrowserService"
