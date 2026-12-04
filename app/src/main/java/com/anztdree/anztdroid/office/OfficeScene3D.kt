package com.anztdree.anztdroid.office

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View as FilamentView
import com.google.android.filament.Viewport
import com.google.android.filament.gltfio.Animator
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/** Kondisi kerja asisten yang tercermin di adegan 3D. */
enum class OfficeMood { Working, Waiting, Idle }

/**
 * Adegan Kantor 3D ELEGAN (GPU, Filament) — direka ulang dari referensi interior
 * eksekutif mewah: lantai marmer dengan permadani hijau tua bersalu emas, dinding
 * krem dengan wainscoting walnut + garis emas, jendela tinggi berkusen kuningan
 * dengan siluet gedung kota + tirai krem, TIGA lampu gantung bola, pita cove emas,
 * rak buku walnut penuh buku, sudut kopi, tanaman besar berepot kuningan, meja
 * samping, lukisan abstrak, papan tulis, jam dinding, dan pintu walnut.
 * SATU-SATUNYA KARYAWAN: "Kita" (badan utuh MULUS — kepala bola, sendi bola,
 * lengan/tungkai silinder) berjalan mengelilingi kantor saat diberi tugas lalu
 * berdiri rileks di samping meja eksekutifnya. Sesuai kenyataan: di chat hanya
 * ada SATU agen, jadi kantor ini hanya diisi SATU karyawan.
 *
 * PERBAIKAN LAYAR HITAM P84 — dua akar masalah dibereskan sekalian:
 *  1) TAMPILAN: semua dinding/plafon di GLB adalah KOTAK SOLID dengan material
 *     doubleSided. Kamera "dollhouse" berada DI LUAR ruangan (jarak ~20 m) dan
 *     garis pandangnya MENEMBUS KOTAK PLAFON — yang tergambar hanyalah muka LUAR
 *     plafon + dinding depan: ruangan (dan "Kita") tak terlihat sama sekali, yang
 *     tampak permukaan redup layaknya layar hitam. Sekarang node "Plafon"
 *     DIKELUARKAN dari adegan sehingga kamera melihat ke DALAM ruangan dari atas
 *     (diorama), dan pitch bawaan dinaikkan agar garis pandang lewat di ATAS
 *     dinding depan (tepi dinding hanya mengisi pita tipis di dasar layar).
 *  2) KOMPOSISI: SurfaceView bergantung pada "lubang transparan" jendela — satu
 *     saja lapisan Compose yang menutupi area adegan membuat permukaannya tak
 *     pernah tampak (yang terlihat latar biru gelap = "hitam"). Diganti
 *     TextureView yang digambar DI DALAM jendela seperti komponen biasa — tak
 *     mungkin tertutup latar manapun, tanpa risiko lubang transparan.
 *
 * JARING PENGAMAN: skybox biru-dalam dibuat SEBELUM model dimuat dan pemuatan GLB
 * dibungkus try/catch — sekalipun model gagal, layar tetap berwarna (tidak pernah
 * hitam) dan aplikasi tetap hidup.
 *
 * KUALITAS FULL HD: tone mapping ACES, bloom lampu, MSAA 4x + FXAA, SSAO,
 * dithering temporal di atas geometri mulus (bola/silinder) — bukan "3D pixel".
 * Kamera bisa diputar dengan geser jari untuk melihat seluruh kantor.
 */
@Composable
fun OfficeScene3D(
    style: OfficeStyle,
    working: Boolean,
    waiting: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val mood = when {
        working -> OfficeMood.Working
        waiting -> OfficeMood.Waiting
        else -> OfficeMood.Idle
    }
    AndroidView(
        modifier = modifier,
        factory = { context -> OfficeFilamentView(context) },
        update = { view ->
            view.mood = mood
            view.reduceMotion = reduceMotion
            view.style = style
        },
        // Pembersihan penuh ditangani onSurfaceTextureDestroyed (detachSurface).
    )
}

@SuppressLint("ClickableViewAccessibility")
class OfficeFilamentView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    var mood: OfficeMood = OfficeMood.Idle
        set(value) {
            field = value
            Office3D.setMood(value)
        }
    var reduceMotion: Boolean = false
        set(value) {
            field = value
            Office3D.setReduceMotion(value)
        }
    var style: OfficeStyle = OfficeStyle()
        set(value) {
            field = value
            Office3D.applyStyle(value)
        }

    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var dragging = false

    init {
        isOpaque = true
        Office3D.ensure(context)
        surfaceTextureListener = this
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x; lastTouchY = event.y; dragging = true; true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging) {
                        Office3D.orbit((event.x - lastTouchX) / width * 2.2f, (event.y - lastTouchY) / height * 1.4f)
                        lastTouchX = event.x; lastTouchY = event.y
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false; true
                }
                else -> false
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Office3D.applyStyle(style)
        Office3D.setMood(mood)
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
        st.setDefaultBufferSize(width, height)
        Office3D.resize(width, height)
        Office3D.attachSurface(Surface(st))
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
        st.setDefaultBufferSize(width, height)
        Office3D.resize(width, height)
        // SwapChain baru untuk dimensi baru — engine dan adegan dipakai ulang.
        Office3D.attachSurface(Surface(st))
    }

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        Office3D.detachSurface()
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow) return
            Office3D.render(frameTimeNanos)
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
}

/**
 * Rumah tunggal (process-wide) untuk mesin Filament beserta adegan kantor — dibuat
 * sekali dan dipakai ulang setiap layar Kantor dibuka; hanya SwapChain yang ikut
 * siklus hidup TextureView. Semua akses dari UI thread (Choreographer) sehingga aman.
 */
private object Office3D {
    const val CLIP_WALK = 0
    const val CLIP_IDLE = 1
    private const val CLIP_WALK_S = 11.6f
    private const val CLIP_IDLE_S = 4.4f
    // Ukuran kantor (dinding X ±4.3, Z ±3.7, tinggi 3.2) + margin kecil.
    private const val ROOM_HALF_W = 7.0
    private const val ROOM_HALF_D = 5.6
    private const val ROOM_H = 3.6
    private const val FOV_DEG = 68.0
    private const val DIST_MIN = 6.0
    private const val DIST_MAX = 26.0
    // Pitch bawaan 0.62 rad: kamera melihat dari atas-utara melewati ATAS dinding
    // depan (tinggi 3.2 m) sehingga interior penuh terlihat; 0.55 = batas bawah
    // agar garis pandang tengah dijamin tidak menabrak dinding depan.
    private const val PITCH_MIN = 0.55
    private const val PITCH_MAX = 1.15
    private const val YAW_MIN = -1.30
    private const val YAW_MAX = 1.30

    private var ready = false
    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: FilamentView? = null
    private var camera: Camera? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null
    private var instance: FilamentInstance? = null
    private var animator: Animator? = null
    private var skybox: Skybox? = null
    private var indirect: IndirectLight? = null
    private var sunEntity = 0

    private var swapChain: SwapChain? = null
    private var lastFrameNs = 0L
    private var animTime = 0f
    private var clip = CLIP_IDLE
    private var reduceMotion = false
    private var yaw = 0.10
    private var pitch = 0.62
    private var viewportWidth = 1
    private var viewportHeight = 1
    private var cameraDist = 14.0
    private var lastStyle: OfficeStyle = OfficeStyle()
    private var lastMood: OfficeMood = OfficeMood.Idle

    fun ensure(context: Context) {
        if (ready) return
        Filament.init()
        Gltfio.init()
        val eng = Engine.create()
        engine = eng
        renderer = eng.createRenderer()
        scene = eng.createScene()
        view = eng.createView()
        // API Filament 1.75.1: createCamera wajib membawa entity.
        val cam = eng.createCamera(EntityManager.get().create())
        camera = cam
        view?.scene = scene
        view?.camera = cam
        // KUALITAS FULL HD (API Filament 1.75.1, semua sudah diverifikasi di AAR):
        view?.antiAliasing = FilamentView.AntiAliasing.FXAA
        view?.setSampleCount(4)                                 // MSAA 4x: tepi halus
        view?.setDithering(FilamentView.Dithering.TEMPORAL)     // gradasi mulus
        view?.setToneMapping(FilamentView.ToneMapping.ACES)     // warna sinematik
        val ao = FilamentView.AmbientOcclusionOptions()          // kontak bayangan
        ao.enabled = true
        ao.radius = 0.35f
        view?.setAmbientOcclusionOptions(ao)
        val bloom = FilamentView.BloomOptions()                 // pendar lampu elegan
        bloom.enabled = true
        bloom.strength = 0.30f
        bloom.threshold = true
        bloom.highlight = 0.80f
        bloom.quality = FilamentView.QualityLevel.MEDIUM
        view?.setBloomOptions(bloom)

        // Cahaya matahari hangat masuk dari arah jendela + cahaya sekitar lembut.
        // Plafon dikeluarkan dari adegan (lihat bawah) sehingga matahari menerangi
        // seluruh interior secara langsung.
        sunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.SUN)
            .color(1.0f, 0.95f, 0.85f)
            .intensity(24_000f)
            .direction(0.30f, -1.00f, 0.55f)
            .castShadows(true)
            .build(eng, sunEntity)
        scene?.addEntity(sunEntity)
        val sh = FloatArray(27)
        sh[0] = 2.00f; sh[1] = 1.90f; sh[2] = 1.70f // sekitar hangat elegan — ditingkatkan agar interior tak gelap
        indirect = IndirectLight.Builder().irradiance(3, sh).build(eng)
        scene?.indirectLight = indirect

        // JARING PENGAMAN #1: skybox biru-dalam dibuat SEBELUM model — sekalipun
        // model gagal dimuat, layar tetap berwarna tema (tidak pernah hitam).
        val sky = floatArrayOf(0.030f, 0.048f, 0.115f, 1f)
        val box = Skybox.Builder().color(sky).build(eng)
        skybox = box
        scene?.skybox = box

        // JARING PENGAMAN #2: kegagalan pemuatan model tidak boleh mengganggu
        // aplikasi — adegan tetap hidup dengan skybox + cahaya di atas.
        try {
            val buffer = context.assets.open("office/office_scene.glb").use { it.readBytes() }
            val byteBuffer = ByteBuffer.allocateDirect(buffer.size).order(ByteOrder.nativeOrder())
            byteBuffer.put(buffer)
            byteBuffer.position(0)
            assetLoader = AssetLoader(eng, UbershaderProvider(eng), EntityManager.get())
            // API gltfio modern: muat aset lewat createAsset + ResourceLoader.
            resourceLoader = ResourceLoader(eng)
            val asset = assetLoader!!.createAsset(byteBuffer)
            if (asset != null) {
                resourceLoader!!.loadResources(asset)
                val inst = asset.instance
                instance = inst
                animator = inst?.animator
                scene?.addEntities(asset.entities)

                // AKAR LAYAR HITAM (1): plafon adalah kotak solid doubleSided yang
                // menutupi pandangan kamera dari atas. Keluarkan dari adegan agar
                // kamera melihat ke DALAM ruangan (view diorama). Lampu gantung,
                // dinding berjendela, dan perabot tetap utuh.
                val plafon = asset.getFirstEntityByName("Plafon")
                if (plafon != 0) scene?.remove(plafon)

                // Panel lampu plafon ikut plafon; jendela/kota/tirai tetap tak
                // memblokir matahari agar ruangan terang dengan bayangan lembut.
                val rm = eng.renderableManager
                for (nm in arrayOf("Jendela", "Kota", "Tirai")) {
                    val e = asset.getFirstEntityByName(nm)
                    if (e != 0) rm.setCastShadows(e, false)
                }
            } else {
                Log.e("Office3D", "office_scene.glb gagal diurai — adegan lanjut tanpa model")
            }
        } catch (t: Throwable) {
            Log.e("Office3D", "GLB gagal dimuat — adegan tetap hidup", t)
            instance = null
            animator = null
        }

        // Empat lampu titik hangat: tiga bola gantung + rak buku — kantor terasa
        // hidup dan mewah juga saat mode malam.
        val lampSpots = arrayOf(
            floatArrayOf(-1.6f, 2.30f, -0.4f),
            floatArrayOf(0.0f, 2.30f, -0.4f),
            floatArrayOf(1.6f, 2.30f, -0.4f),
            floatArrayOf(-3.85f, 1.85f, 0.2f),
        )
        for (p in lampSpots) {
            val e = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.POINT)
                .color(1.0f, 0.72f, 0.42f)
                .intensity(3_000f)
                .position(p[0], p[1], p[2])
                .falloff(8.0f)
                .castShadows(false)
                .build(eng, e)
            scene?.addEntity(e)
        }

        ready = true
        applyStyle(lastStyle)
        setMood(lastMood)
    }

    fun attachSurface(surface: Surface) {
        val eng = engine ?: return
        swapChain?.let {
            eng.flushAndWait()
            eng.destroySwapChain(it)
        }
        swapChain = eng.createSwapChain(surface)
        lastFrameNs = 0L
    }

    fun detachSurface() {
        val eng = engine ?: return
        swapChain?.let { eng.flushAndWait(); eng.destroySwapChain(it) }
        swapChain = null
    }

    fun resize(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            viewportWidth = width
            viewportHeight = height
        }
    }

    fun orbit(dx: Float, dy: Float) {
        yaw = (yaw + dx).coerceIn(YAW_MIN, YAW_MAX)
        pitch = (pitch + dy).coerceIn(PITCH_MIN, PITCH_MAX)
    }

    fun setReduceMotion(value: Boolean) {
        reduceMotion = value
        lastFrameNs = 0L
        animTime = 0f
        if (value) {
            // Mode gerak minim: pose netral di meja, bukan di tengah lintasan.
            val t = if (clip == CLIP_WALK) 0f else 0.5f
            animator?.applyAnimation(clip, t)
            animator?.updateBoneMatrices()
        }
    }

    fun setMood(mood: OfficeMood) {
        lastMood = mood
        // Diberi tugas: Kita BERJALAN mengelilingi kantor. Senggang/menunggu: berdiri rileks.
        clip = if (mood == OfficeMood.Working) CLIP_WALK else CLIP_IDLE
        // Layar monitor: menyala saat bekerja, kuning saat menunggu izin, redup saat senggang
        val emissive = when (mood) {
            OfficeMood.Working -> toLinear3(lastStyle.glow)
            OfficeMood.Waiting -> floatArrayOf(1.00f, 0.62f, 0.15f)
            OfficeMood.Idle -> floatArrayOf(0.10f, 0.14f, 0.22f)
        }
        // API MaterialInstance 1.75.1: tidak ada overload float[], pakai float terpisah.
        setMaterial("screen_mat") { it.setParameter("emissiveFactor", emissive[0], emissive[1], emissive[2]) }
    }

    fun applyStyle(style: OfficeStyle) {
        lastStyle = style
        if (!ready) return
        setMaterial("wall_mat") { setBaseColor(it, style.wall) }
        setMaterial("floor_mat") { setBaseColor(it, style.floor) }
        setMaterial("desk_mat") { setBaseColor(it, style.desk) }
        setMaterial("skin_mat") { setBaseColor(it, style.skin) }
        setMaterial("hair_mat") { setBaseColor(it, style.hair) }
        setMaterial("shirt_mat") { setBaseColor(it, style.shirt) }
        setMaterial("pants_mat") { setBaseColor(it, style.pants) }
        // Panel lampu plafon sudah ikut keluar bersama plafon; kaca jendela tetap
        // mengikuti siang/malam.
        val windowEmissive = if (style.night) floatArrayOf(0.10f, 0.14f, 0.30f) else floatArrayOf(0.55f, 0.78f, 0.92f)
        setMaterial("window_mat") { it.setParameter("emissiveFactor", windowEmissive[0], windowEmissive[1], windowEmissive[2]) }
    }

    private inline fun setMaterial(name: String, block: (MaterialInstance) -> Unit) {
        instance?.materialInstances?.forEach { mi -> if (mi.name == name) block(mi) }
    }

    // API MaterialInstance 1.75.1: setParameter hanya menerima 1-4 float, bukan float[].
    private fun setBaseColor(mi: MaterialInstance, argb: Int) {
        mi.setParameter("baseColorFactor", lin(argb, 16), lin(argb, 8), lin(argb, 0), 1f)
    }

    private fun toLinear3(argb: Int): FloatArray = floatArrayOf(lin(argb, 16), lin(argb, 8), lin(argb, 0))

    private fun lin(argb: Int, shift: Int): Float = pow22(((argb shr shift) and 0xFF) / 255f)

    private fun pow22(v: Float): Float = Math.pow(v.toDouble(), 2.2).toFloat()

    fun render(frameTimeNanos: Long) {
        val eng = engine ?: return
        val sw = swapChain ?: return
        val r = renderer ?: return
        val v = view ?: return
        val cam = camera ?: return
        if (lastFrameNs != 0L && !reduceMotion) {
            animTime += (frameTimeNanos - lastFrameNs) / 1e9f
        }
        lastFrameNs = frameTimeNanos
        if (reduceMotion) {
            val t = if (clip == CLIP_WALK) 0f else 0.5f
            animator?.applyAnimation(clip, t)
        } else {
            val t = if (clip == CLIP_WALK) animTime % CLIP_WALK_S else animTime % CLIP_IDLE_S
            animator?.applyAnimation(clip, t)
        }
        animator?.updateBoneMatrices()
        updateCamera(cam, v)
        if (r.beginFrame(sw, frameTimeNanos)) {
            r.render(v)
            r.endFrame()
        }
    }

    private fun updateCamera(cam: Camera, v: FilamentView) {
        if (viewportWidth > 1 && viewportHeight > 1) {
            v.viewport = Viewport(0, 0, viewportWidth, viewportHeight)
            val aspect = viewportWidth.toDouble() / viewportHeight.toDouble()
            val t = Math.tan(Math.toRadians(FOV_DEG / 2.0))
            // Rentang vertikal yang harus muat: jejak kedalaman kantor (miring sesuai
            // pitch) + tinggi ruangan — sehingga kantor UTUH terlihat di layar penuh.
            val vertExtent = ROOM_HALF_D * 2.0 * sin(pitch) + ROOM_H * cos(pitch)
            cameraDist = maxOf(ROOM_HALF_W / (t * aspect), vertExtent / (2.0 * t)).coerceIn(DIST_MIN, DIST_MAX)
            cam.setProjection(FOV_DEG, aspect, 0.1, 150.0, Camera.Fov.VERTICAL)
        }
        val cx = 0.0
        val cy = 1.05
        val cz = -0.20
        val cp = cos(pitch)
        val ex = cx + cameraDist * sin(yaw) * cp
        val ey = cy + cameraDist * sin(pitch)
        val ez = cz + cameraDist * cos(yaw) * cp
        cam.lookAt(ex, ey, ez, cx, cy, cz, 0.0, 1.0, 0.0)
    }
}
