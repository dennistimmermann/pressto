@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tmrmn.skippy

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Bumped by Main on any preference change and on resume. prefs reads it, and so does context(), for Setup: composables that
// use them recompose whenever either may have changed.
val tick = mutableIntStateOf(0)

@Composable
fun context():Context {
    tick.intValue
    return LocalContext.current
}

// Every screen. The note's have it out (Main), a trigger's four carry it and their Part; Agree is the standalone disclosure (StepPage).
enum class Page(val trigger:Trigger?=null, val part:Part?=null) {
    Welcome, Settings, Timing, Note, Place, Corners, Colours, Timeout, Apps, Access, About, Agree,
    Up(Trigger.Up,Part.All), UpAction(Trigger.Up,Part.Action), UpVibration(Trigger.Up,Part.Vibration), UpApp(Trigger.Up,Part.App),
    Down(Trigger.Down,Part.All), DownAction(Trigger.Down,Part.Action), DownVibration(Trigger.Down,Part.Vibration), DownApp(Trigger.Down,Part.App),
    UpTriple(Trigger.UpTriple,Part.All), UpTripleAction(Trigger.UpTriple,Part.Action), UpTripleVibration(Trigger.UpTriple,Part.Vibration), UpTripleApp(Trigger.UpTriple,Part.App),
    DownTriple(Trigger.DownTriple,Part.All), DownTripleAction(Trigger.DownTriple,Part.Action), DownTripleVibration(Trigger.DownTriple,Part.Vibration), DownTripleApp(Trigger.DownTriple,Part.App),
    UpLong(Trigger.UpLong,Part.All), UpLongAction(Trigger.UpLong,Part.Action), UpLongVibration(Trigger.UpLong,Part.Vibration), UpLongApp(Trigger.UpLong,Part.App),
    DownLong(Trigger.DownLong,Part.All), DownLongAction(Trigger.DownLong,Part.Action), DownLongVibration(Trigger.DownLong,Part.Vibration), DownLongApp(Trigger.DownLong,Part.App),
}
enum class Part { All, Action, Vibration, App }
fun Trigger.page(part:Part=Part.All) = Page.entries.first { it.trigger==this && it.part==part }

class Nav(private val stack:MutableState<List<Page>>) {
    val page get() = stack.value.last()
    val depth get() = stack.value.size
    val canBack get() = depth>1
    fun open(p:Page) { stack.value += p }
    fun back() { stack.value = stack.value.dropLast(1) }
    // Ends onboarding: the given page becomes the only one.
    fun reset(p:Page) { stack.value = listOf(p) }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("No Nav") }
// Per page, so a page sliding out keeps its own back arrow (or none) instead of the new page's.
val LocalDeep = staticCompositionLocalOf { false }

val Context.version get() = packageManager.getPackageInfo(packageName,0).versionName!!
val Context.build get() = packageManager.getPackageInfo(packageName,0).longVersionCode
@Composable
fun onOff(on:Boolean) = string(if(on) R.string.on else R.string.off)

// Every text gets the app's name as %1$s (texts without it ignore it).
@Composable
fun string(id:Int, vararg args:Any) = stringResource(id,stringResource(R.string.app_name),*args)

@Composable
fun SkippyTheme(content:@Composable ()->Unit) {
    val c = LocalContext.current
    MaterialExpressiveTheme(
        colorScheme = if(isSystemInDarkTheme()) dynamicDarkColorScheme(c) else dynamicLightColorScheme(c),
        motionScheme = MotionScheme.expressive(),
        typography = typography,
        content = content,
    )
}

// The system's type, as Android's Settings uses it: on Pixels one tuned Google Sans Flex family per Material style
// ("variable-body-large" …); elsewhere Android falls back to the phone's own default font for a family it doesn't have.
private fun family(name:String) = FontFamily(android.graphics.Typeface.create("variable-$name",android.graphics.Typeface.NORMAL))
private fun TextStyle.system(name:String) = copy(fontFamily=family(name))
private val typography = Typography().run { Typography(
    displayLarge.system("display-large"),displayMedium.system("display-medium"),displaySmall.system("display-small"),
    headlineLarge.system("headline-large"),headlineMedium.system("headline-medium"),headlineSmall.system("headline-small"),
    titleLarge.system("title-large"),titleMedium.system("title-medium"),titleSmall.system("title-small"),
    bodyLarge.system("body-large"),bodyMedium.system("body-medium"),bodySmall.system("body-small"),
    labelLarge.system("label-large"),labelMedium.system("label-medium"),labelSmall.system("label-small"),
) }

// A switch with Android's ✓ and ✕ in its knob, as in Settings; without set it only shows its row's state.
@Composable
fun Switched(on:Boolean, modifier:Modifier=mute, set:((Boolean)->Unit)?=null) = Switch(on,set,modifier,thumbContent={
    Icon(painterResource(if(on) R.drawable.ic_check else R.drawable.ic_close),null,Modifier.size(SwitchDefaults.IconSize))
})

// Settings' collapsed bar: 8 dp lower than Material's.
private val collapsed = 56.dp

// A page with a collapsing large title and a back arrow when there is a page to go back to. With lockup the expanded
// title is the logo and wordmark (S2); collapsed, a smaller one whose logo sits where sub-pages have the back button. aside leaves
// a strip free for Side Note, which stays out on its own pages; not while the phone lies, as it is at another edge then.
@Composable
fun Screen(title:String, gap:Dp=12.dp, lockup:Boolean=false, aside:Boolean=false, content:LazyListScope.()->Unit) {
    val nav = LocalNav.current
    val list = rememberLazyListState()
    // Like Android's Settings, a sub-page opens with its title collapsed; pulling down expands it.
    val deep = LocalDeep.current
    // Expanded titles sit as low as in Android's Settings (measured on a Pixel: 54 dp below Material's default); the logo's
    // wordmark shares their baseline.
    val expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithoutSubtitleExpandedHeight+54.dp
    val limit = with(LocalDensity.current) { (collapsed-expandedHeight).toPx() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState(limit,if(deep) limit else 0f))
    val dir = LocalLayoutDirection.current
    val page = MaterialTheme.colorScheme.surfaceContainer
    val c = context()
    val config = LocalConfiguration.current
    val strip = if(aside && c.sideNote() && config.orientation==Configuration.ORIENTATION_PORTRAIT) (SideNote.deeper*maxOf(1f,config.fontScale)-6).dp else 0.dp
    val start by animateDpAsState(if(c.sideNoteLeft()) strip else 0.dp)
    val end by animateDpAsState(if(c.sideNoteLeft()) 0.dp else strip)
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = page,
        topBar = {
            LargeFlexibleTopAppBar(
                // The bar draws the title twice, large below and small on top, and crossfades them; the small one has the
                // smaller text style. Each keeps its own size, so neither jumps mid-scroll.
                title = {
                    val big = LocalTextStyle.current.fontSize>MaterialTheme.typography.titleLarge.fontSize
                    // As in Settings: titles in the emphasized faces, expanded ones 24 dp from the edge (8 dp more than Material's).
                    when {
                        lockup && big -> Lockup(60.dp,44.sp,Modifier.padding(start=8.dp))
                        lockup -> Lockup(40.dp,29.sp,Modifier.padding(start=8.dp))
                        big -> Text(title,Modifier.padding(start=8.dp),style=LocalTextStyle.current.copy(fontFamily=family("display-small-emphasized"),fontWeight=FontWeight.Medium))
                        else -> Text(title,style=LocalTextStyle.current.copy(fontFamily=family("title-large-emphasized"),fontWeight=FontWeight.Medium))
                    }
                },
                // In a circle, like Android's own Settings, and spaced like it: 24 dp from the edge, about 20 dp to the title.
                navigationIcon = { if(deep) FilledTonalIconButton(onClick=nav::back,Modifier.padding(start=16.dp,end=11.dp),colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    Icon(painterResource(R.drawable.ic_arrow_back),string(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor=page,scrolledContainerColor=page),
                scrollBehavior = scroll,
                collapsedHeight = collapsed,
                expandedHeight = expandedHeight,
            )
        },
    ) { padding ->
        LazyColumn(
            // The keyboard shrinks the list instead of covering it; Scaffold's own insets are already in the padding.
            // The whole page takes drags, also below the last item.
            Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding(),
            list,
            // Side insets too: in landscape Android's bar sits at the side.
            // The bar aligns the lockup by its text baseline, so the gap below the logo comes from the list.
            contentPadding = PaddingValues(padding.calculateStartPadding(dir)+16.dp+start,padding.calculateTopPadding()+if(lockup) 40.dp else 0.dp,
                padding.calculateEndPadding(dir)+16.dp+end,padding.calculateBottomPadding()+40.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
            content = content,
        )
    }
}

// Segment shapes by position; a selected or checked row keeps its shape, so a group's outline stays put.
@Composable
fun segment(i:Int, n:Int) = ListItemDefaults.segmentedShapes(i,n).let { it.copy(selectedShape=it.shape) }

// A segment whose top and bottom corners turn between a group's outer and inner ones.
@Composable
fun rounded(top:Boolean, bottom:Boolean):ListItemShapes {
    val (outer,inner) = with(LocalDensity.current) { listOf(segment(0,1),segment(1,3)).map { (it.shape as CornerBasedShape).topStart.toPx(Size.Zero,this) } }
    val above by animateFloatAsState(if(top) outer else inner)
    val below by animateFloatAsState(if(bottom) outer else inner)
    val shape = RoundedCornerShape(above,above,below,below)
    return segment(1,3).copy(shape=shape,selectedShape=shape)
}

@Composable
// Starts 24 dp from the screen edge, like Settings' headings.
fun Heading(title:String) = Text(title,Modifier.padding(start=8.dp,top=16.dp,bottom=4.dp).semantics { heading() },
    MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.titleSmall)

// Pixel-Settings group: optional header, rows joined with segment shapes. Radio lists pass Modifier.selectableGroup().
@Composable
fun Section(title:String?, vararg rows:@Composable (ListItemShapes)->Unit, modifier:Modifier=Modifier) {
    Column(modifier,Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        if(title!=null) Heading(title)
        rows.forEachIndexed { i,row -> row(segment(i,rows.size)) }
    }
}

@Composable
fun Note(text:String) = Text(text,Modifier.padding(horizontal=16.dp),MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)

@Composable
fun Glyph(icon:Int) = Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
    Alignment.Center) {
    Icon(painterResource(icon),null,Modifier.size(22.dp),MaterialTheme.colorScheme.onSecondaryContainer)
}

// Pixel Settings look: bright rows on a tinted page; a checked or selected row keeps the plain colour.
@Composable
fun rowColors(color:Color=MaterialTheme.colorScheme.surfaceBright) = ListItemDefaults.segmentedColors(containerColor=color,selectedContainerColor=color,disabledContainerColor=color)

// A row's title in Settings' weight (Material's title medium, one step heavier than list items' default).
@Composable
fun Title(text:String) = Text(text,style=MaterialTheme.typography.titleMedium)

@Composable
private fun Summary(text:String?):(@Composable ()->Unit)? = text?.let { { Text(it) } }

// image, such as an app's icon, takes the place of icon.
@Composable
fun Item(shapes:ListItemShapes, icon:Int?, title:String, summary:String?=null, onClick:(()->Unit)?=null, enabled:Boolean=true, image:ImageBitmap?=null) {
    val leading:(@Composable ()->Unit)? = if(image!=null) { { Image(image,null,Modifier.size(40.dp)) } } else icon?.let { { Box(Modifier.alpha(if(enabled) 1f else .38f)) { Glyph(it) } } }
    if(onClick==null) SegmentedListItem(shapes,leadingContent=leading,supportingContent=Summary(summary),colors=rowColors()) { Title(title) }
    else SegmentedListItem(onClick,shapes,enabled=enabled,leadingContent=leading,supportingContent=Summary(summary),colors=rowColors()) { Title(title) }
}

// A row that opens another page.
@Composable
fun Link(shapes:ListItemShapes, icon:Int, title:String, summary:String?, page:Page, enabled:Boolean=true, image:ImageBitmap?=null) {
    val nav = LocalNav.current
    Item(shapes,icon,title,summary,{ nav.open(page) },enabled,image)
}

// A page's main switch: a large tonal card.
@Composable
fun MainSwitch(title:String, on:Boolean, set:(Boolean)->Unit) =
    Surface(checked=on,onCheckedChange=set,modifier=switch,shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.heightIn(min=80.dp).padding(20.dp,16.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
            Switched(on)
        }
    }

// A switch row for a boolean preference.
@Composable
fun PrefSwitch(shapes:ListItemShapes, icon:Int, title:String, key:String, on:Boolean, summary:String?=null, enabled:Boolean=true) {
    val prefs = context().prefs
    SwitchRow(shapes,icon,title,on,summary,enabled) { prefs.edit().putBoolean(key,it).apply() }
}

@Composable
fun SwitchRow(shapes:ListItemShapes, icon:Int, title:String, on:Boolean, summary:String?, enabled:Boolean, set:(Boolean)->Unit) =
    SegmentedListItem(on,set,shapes,switch,enabled=enabled,leadingContent={ Glyph(icon) },supportingContent=Summary(summary),
        trailingContent={ Switched(on) },colors=rowColors()) { Title(title) }

// Roles for whole rows and cards; their drawn Switch or RadioButton is muted, as Android only reports a row's role
// when no child has one.
val switch = Modifier.semantics { role = Role.Switch }
val radio = Modifier.semantics { role = Role.RadioButton }
val mute = Modifier.clearAndSetSemantics {}

// A notice that something is on, in a fixed success green: the theme has no green role.
@Composable
fun OnNotice(text:String) {
    val dark = isSystemInDarkTheme()
    Notice(onOff(true),text,Color(if(dark) 0xFF1E4D2B else 0xFFC4EED0),Color(if(dark) 0xFFB6F2C3 else 0xFF0B3D1E))
}

// A status or problem card, with an optional button that fixes it.
@Composable
fun Notice(title:String, text:String, container:Color, content:Color, action:String?=null, onAction:()->Unit={}) =
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),color=container,contentColor=content) {
        Column(Modifier.heightIn(min=80.dp).padding(20.dp,16.dp),Arrangement.spacedBy(8.dp,Alignment.CenterVertically)) {
            Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
            Text(text,style=MaterialTheme.typography.bodyMedium)
            if(action!=null) Button(onAction,Modifier.padding(top=4.dp),colors=ButtonDefaults.buttonColors(content,container)) { Text(action) }
        }
    }

// The wordmark's face (W3): Unbounded, a variable font, at Bold.
private val unbounded = FontFamily(Font(R.font.unbounded,FontWeight.Bold,variationSettings=FontVariation.Settings(FontVariation.weight(700))))

// Logo and wordmark, read as the app's name.
@Composable
fun Lockup(logo:Dp, size:TextUnit, modifier:Modifier=Modifier) {
    val name = stringResource(R.string.app_name)
    Row(modifier.clearAndSetSemantics { contentDescription=name },Arrangement.spacedBy(logo*0.29f),Alignment.CenterVertically) {
        Image(painterResource(R.drawable.mark),null,Modifier.size(logo).background(Color.Black,CircleShape))
        Text(name,fontFamily=unbounded,fontSize=size,lineHeight=size,letterSpacing=(-0.5).sp)
    }
}
