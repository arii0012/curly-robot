package com.codewall
import android.content.Context
import org.json.JSONObject

class Prefs(ctx: Context, name: String = "cfg") {
    val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
    private fun si(k: String, d: Int) = sp.getInt(k, d)
    private fun sb(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun sf(k: String, d: Float) = sp.getFloat(k, d)
    private fun ss(k: String, d: String) = sp.getString(k, d) ?: d
    private fun pi(k: String, v: Int) { sp.edit().putInt(k, v).apply() }
    private fun pb(k: String, v: Boolean) { sp.edit().putBoolean(k, v).apply() }
    private fun pf(k: String, v: Float) { sp.edit().putFloat(k, v).apply() }
    private fun ps(k: String, v: String) { sp.edit().putString(k, v).apply() }

    var scene: Int get() = si("scene", 0); set(v) = pi("scene", v)
    var shapeA: String get() = ss("shapeA", "b:0"); set(v) = ps("shapeA", v)
    var shapeB: String get() = ss("shapeB", ""); set(v) = ps("shapeB", v)
    var mode: Int get() = si("mode", 0); set(v) = pi("mode", v)
    var fps: Int get() = si("fps", 30); set(v) = pi("fps", v)
    var eco: Int get() = si("eco", 60); set(v) = pi("eco", v)
    var speed: Float get() = sf("speed", 1f); set(v) = pf("speed", v)
    var depth: Float get() = sf("depth", 1f); set(v) = pf("depth", v)
    var lineW: Float get() = sf("lineW", 1f); set(v) = pf("lineW", v)
    var scale: Float get() = sf("scale", 1f); set(v) = pf("scale", v)
    var density: Float get() = sf("density", 1f); set(v) = pf("density", v)
    var colorInt: Int get() = si("colorInt", 0xFF4DFF88.toInt()); set(v) = pi("colorInt", v)
    var rainbow: Boolean get() = sb("rainbow", false); set(v) = pb("rainbow", v)
    var glow: Boolean get() = sb("glow", true); set(v) = pb("glow", v)
    var bg: Int get() = si("bg", 0); set(v) = pi("bg", v)
    var bright: Float get() = sf("bright", 1f); set(v) = pf("bright", v)
    var night: Boolean get() = sb("night", false); set(v) = pb("night", v)
    var touch: Boolean get() = sb("touch", true); set(v) = pb("touch", v)
    var parallax: Boolean get() = sb("parallax", true); set(v) = pb("parallax", v)
    var target: Int get() = si("target", 0); set(v) = pi("target", v)
    var words: String get() = ss("words", "I love you,Sweetheart,Je t'aime,Forever,Always,Love,Te amo,Me & you,Mi vida"); set(v) = ps("words", v)
    var message: String get() = ss("message", "Каждый удар моего сердца носит твоё имя."); set(v) = ps("message", v)
    var label: String get() = ss("label", "I LOVE YOU"); set(v) = ps("label", v)
    var wJson: String get() = ss("wJson", "[]"); set(v) = ps("wJson", v)
    var posX: Float get() = sf("posX", 0.5f); set(v) = pf("posX", v)
    var posY: Float get() = sf("posY", 0.46f); set(v) = pf("posY", v)
    var quality: Int get() = si("quality", 1); set(v) = pi("quality", v)
    var saver: Boolean get() = sb("saver", true); set(v) = pb("saver", v)
    var author: String get() = ss("author", "аноним"); set(v) = ps("author", v)
    var stamp: Long get() = sp.getLong("stamp", 0); set(v) { sp.edit().putLong("stamp", v).apply() }
    // парные обои: блокировка -> рабочий стол
    var pair: Boolean get() = sb("pair", false); set(v) = pb("pair", v)
    var lockScene: Int get() = si("lockScene", -1); set(v) = pi("lockScene", v)
    var lockScale: Float get() = sf("lockScale", 0.5f); set(v) = pf("lockScale", v)
    var lockX: Float get() = sf("lockX", 0.5f); set(v) = pf("lockX", v)
    var lockY: Float get() = sf("lockY", 0.36f); set(v) = pf("lockY", v)
    var lockBright: Float get() = sf("lockBright", 1f); set(v) = pf("lockBright", v)
    var lockSpeed: Float get() = sf("lockSpeed", 1.5f); set(v) = pf("lockSpeed", v)
    var lockWidgets: Boolean get() = sb("lockWidgets", true); set(v) = pb("lockWidgets", v)
    var pairDur: Float get() = sf("pairDur", 1.3f); set(v) = pf("pairDur", v)
    var pairEase: Int get() = si("pairEase", 1); set(v) = pi("pairEase", v)
    // тонкие настройки сцен
    var planetStyle: Int get() = si("planetStyle", 0); set(v) = pi("planetStyle", v)
    var ring: Boolean get() = sb("ring", true); set(v) = pb("ring", v)
    var codeText: String get() = ss("codeText", ""); set(v) = ps("codeText", v)
    var holeTilt: Float get() = sf("holeTilt", 0.42f); set(v) = pf("holeTilt", v)
    var holeRoll: Float get() = sf("holeRoll", -0.75f); set(v) = pf("holeRoll", v)
    var holeRings: Int get() = si("holeRings", 18); set(v) = pi("holeRings", v)
    var giftLoop: Float get() = sf("giftLoop", 14f); set(v) = pf("giftLoop", v)
    var beat: Float get() = sf("beat", 1f); set(v) = pf("beat", v)
    var heartSpin: Float get() = sf("heartSpin", 1f); set(v) = pf("heartSpin", v)
    var giftShape: String get() = ss("giftShape", "b:2"); set(v) = ps("giftShape", v)
    var heartShape: Int get() = si("heartShape", 0); set(v) = pi("heartShape", v)
    var galVar: Int get() = si("galVar", 0); set(v) = pi("galVar", v)
    var mxVar: Int get() = si("mxVar", 0); set(v) = pi("mxVar", v)
    var moon: Boolean get() = sb("moon", true); set(v) = pb("moon", v)
    var static: Boolean get() = sb("static", false); set(v) = pb("static", v)
    var staticT: Float get() = sf("staticT", 6f); set(v) = pf("staticT", v)
    var hud: Boolean get() = sb("hud", true); set(v) = pb("hud", v)
    var uiAnim: Boolean get() = sb("uiAnim", true); set(v) = pb("uiAnim", v)
    var customH: Float get() = sf("customH", 200f); set(v) = pf("customH", v)
    var customS: Float get() = sf("customS", 0.7f); set(v) = pf("customS", v)
    var customV: Float get() = sf("customV", 0.95f); set(v) = pf("customV", v)
    var customA: Float get() = sf("customA", 0.7f); set(v) = pf("customA", v)
    var prevLive: String get() = ss("prevLive", ""); set(v) = ps("prevLive", v)
    var prevStatic: Boolean get() = sb("prevStatic", false); set(v) = pb("prevStatic", v)
    // интерфейс: сайдбар и стекло, цвета свечения и тени
    var dockSide: Int get() = si("dockSide", 0); set(v) = pi("dockSide", v)
    var dockGlass: Float get() = sf("dockGlass", 0.5f); set(v) = pf("dockGlass", v)
    var dockRadius: Float get() = sf("dockRadius", 1f); set(v) = pf("dockRadius", v)
    var dockIcon: Float get() = sf("dockIcon", 1f); set(v) = pf("dockIcon", v)
    var dockAuto: Boolean get() = sb("dockAuto", false); set(v) = pb("dockAuto", v)
    var colGlow: Int get() = si("colGlow", 0); set(v) = pi("colGlow", v)
    var colShadow: Int get() = si("colShadow", 0); set(v) = pi("colShadow", v)
    // 3D: радуга, управление пальцем, фото-рельеф
    var modelTouch: Boolean get() = sb("modelTouch", false); set(v) = pb("modelTouch", v)
    var modelRbSat: Float get() = sf("modelRbSat", 0.65f); set(v) = pf("modelRbSat", v)
    var modelRbBright: Float get() = sf("modelRbBright", 1f); set(v) = pf("modelRbBright", v)
    var modelRbSpeed: Float get() = sf("modelRbSpeed", 1f); set(v) = pf("modelRbSpeed", v)
    var modelRbScale: Float get() = sf("modelRbScale", 1f); set(v) = pf("modelRbScale", v)
    var reliefImg: String get() = ss("reliefImg", ""); set(v) = ps("reliefImg", v)
    var reliefDepth: Float get() = sf("reliefDepth", 0.4f); set(v) = pf("reliefDepth", v)
    var reliefGrid: Int get() = si("reliefGrid", 44); set(v) = pi("reliefGrid", v)
    var reliefMode: Int get() = si("reliefMode", 0); set(v) = pi("reliefMode", v)
    var reliefInvert: Boolean get() = sb("reliefInvert", false); set(v) = pb("reliefInvert", v)
    var reliefSmooth: Int get() = si("reliefSmooth", 1); set(v) = pi("reliefSmooth", v)
    var reliefColor: Boolean get() = sb("reliefColor", true); set(v) = pb("reliefColor", v)
    // ночной режим и рябь
    var nightFrom: Int get() = si("nightFrom", 1320); set(v) = pi("nightFrom", v)
    var nightTo: Int get() = si("nightTo", 420); set(v) = pi("nightTo", v)
    var nightLevel: Float get() = sf("nightLevel", 0.45f); set(v) = pf("nightLevel", v)
    var nightWarm: Float get() = sf("nightWarm", 0.3f); set(v) = pf("nightWarm", v)
    var nightFade: Int get() = si("nightFade", 30); set(v) = pi("nightFade", v)
    var nightPreview: Boolean get() = sb("nightPreview", false); set(v) = pb("nightPreview", v)
    var rippleStyle: Int get() = si("rippleStyle", 0); set(v) = pi("rippleStyle", v)
    var asciiQuality: Int get() = si("asciiQuality", 1); set(v) = pi("asciiQuality", v)
    // установка и устойчивость обоев
    var applyTarget: Int get() = si("applyTarget", 0); set(v) = pi("applyTarget", v)
    var wpEnabled: Boolean get() = sb("wpEnabled", false); set(v) = pb("wpEnabled", v)
    // ASCII-режим
    var asciiOn: Boolean get() = sb("asciiOn", false); set(v) = pb("asciiOn", v)
    var asciiCols: Int get() = si("asciiCols", 90); set(v) = pi("asciiCols", v)
    var asciiRamp: Int get() = si("asciiRamp", 1); set(v) = pi("asciiRamp", v)
    var asciiMode: Int get() = si("asciiMode", 0); set(v) = pi("asciiMode", v)
    var asciiScan: Float get() = sf("asciiScan", 0.5f); set(v) = pf("asciiScan", v)
    var asciiBg: Float get() = sf("asciiBg", 0.08f); set(v) = pf("asciiBg", v)
    var asciiImg: String get() = ss("asciiImg", ""); set(v) = ps("asciiImg", v)
    var asciiAnim: Int get() = si("asciiAnim", 3); set(v) = pi("asciiAnim", v)
    // обучение и подсказки
    var tutSeen: Boolean get() = sb("tutSeen", false); set(v) = pb("tutSeen", v)
    var tutHide: Boolean get() = sb("tutHide", false); set(v) = pb("tutHide", v)
    var tutSteps: Int get() = si("tutSteps", 0); set(v) = pi("tutSteps", v)
    // парные обои: расширения
    var pairStyle: Int get() = si("pairStyle", 0); set(v) = pi("pairStyle", v)
    var lockColorOn: Boolean get() = sb("lockColorOn", false); set(v) = pb("lockColorOn", v)
    var lockColor: Int get() = si("lockColor", 0xFF7FD6FF.toInt()); set(v) = pi("lockColor", v)
    // действие на двойной тап по обоям
    var dblTap: Int get() = si("dblTap", 0); set(v) = pi("dblTap", v)
    // 3D-модель: дополнительные настройки
    var modelScale: Float get() = sf("modelScale", 1f); set(v) = pf("modelScale", v)
    var modelTumble: Float get() = sf("modelTumble", 0f); set(v) = pf("modelTumble", v)
    var modelColor: Int get() = si("modelColor", 0); set(v) = pi("modelColor", v)
    // неоновая кисть
    var brushJson: String get() = ss("brushJson", "[]"); set(v) = ps("brushJson", v)
    var brushOn: Boolean get() = sb("brushOn", true); set(v) = pb("brushOn", v)
    var brushSpeed: Float get() = sf("brushSpeed", 1f); set(v) = pf("brushSpeed", v)
    var brushGlow: Float get() = sf("brushGlow", 1f); set(v) = pf("brushGlow", v)
    var brushParticles: Boolean get() = sb("brushParticles", true); set(v) = pb("brushParticles", v)
    var brushColor: Int get() = si("brushColor", 0xFFFF2D6F.toInt()); set(v) = pi("brushColor", v)
    var brushWidth: Float get() = sf("brushWidth", 4f); set(v) = pf("brushWidth", v)
    var brushStyle: Int get() = si("brushStyle", 0); set(v) = pi("brushStyle", v)
    // 3D-модели
    var modelId: String get() = ss("modelId", "m:0"); set(v) = ps("modelId", v)
    var modelStyle: Int get() = si("modelStyle", 0); set(v) = pi("modelStyle", v)
    var modelSpin: Float get() = sf("modelSpin", 0.6f); set(v) = pf("modelSpin", v)
    var modelGyro: Boolean get() = sb("modelGyro", true); set(v) = pb("modelGyro", v)
    var modelShine: Float get() = sf("modelShine", 0.6f); set(v) = pf("modelShine", v)
    var modelLight: Float get() = sf("modelLight", 0.9f); set(v) = pf("modelLight", v)
    var modelAxis: Int get() = si("modelAxis", 0); set(v) = pi("modelAxis", v)
    // оформление приложения
    var skin: Int get() = si("skin", 0); set(v) = pi("skin", v)
    var accentCustom: Int get() = si("accentCustom", 0); set(v) = pi("accentCustom", v)
    var corners: Int get() = si("corners", 1); set(v) = pi("corners", v)
    var skinWithTheme: Boolean get() = sb("skinWithTheme", true); set(v) = pb("skinWithTheme", v)
    // автосмена сборок
    var shuffle: Int get() = si("shuffle", 0); set(v) = pi("shuffle", v)
    var shuffleAt: Long get() = sp.getLong("shuffleAt", 0); set(v) { sp.edit().putLong("shuffleAt", v).apply() }
    var shuffleIdx: Int get() = si("shuffleIdx", 0); set(v) = pi("shuffleIdx", v)

    fun snapshot(skip: Set<String>): String {
        val o = JSONObject()
        for ((k, v) in sp.all) {
            if (k in skip) continue
            when (v) {
                is Int -> o.put(k, "i:$v"); is Long -> o.put(k, "l:$v"); is Float -> o.put(k, "f:$v")
                is Boolean -> o.put(k, "b:$v"); is String -> o.put(k, "s:$v")
            }
        }
        return o.toString()
    }

    fun restore(txt: String): Boolean {
        return try {
            val o = JSONObject(txt); val e = sp.edit(); val it = o.keys()
            while (it.hasNext()) {
                val k = it.next(); val s = o.getString(k); val v = s.substring(2)
                when (s[0]) {
                    'i' -> e.putInt(k, v.toInt()); 'l' -> e.putLong(k, v.toLong()); 'f' -> e.putFloat(k, v.toFloat())
                    'b' -> e.putBoolean(k, v.toBoolean()); 's' -> e.putString(k, v)
                }
            }
            e.putLong("stamp", System.currentTimeMillis()).apply(); true
        } catch (ex: Exception) { false }
    }

    fun saveBackup() { ps("backup", snapshot(SKIP)) }
    fun restoreBackup(): Boolean { val t = sp.getString("backup", null) ?: return false; return restore(t) }

    companion object {
        val PALETTE = intArrayOf(
            0xFFFFFFFF.toInt(), 0xFF4DFF88.toInt(), 0xFFFFB000.toInt(), 0xFF3DD6FF.toInt(),
            0xFFFF5DA8.toInt(), 0xFFFF4D4D.toInt(), 0xFFB07CFF.toInt(), 0xFFFF6A00.toInt()
        )
        val PALETTE2 = intArrayOf(
            0xFFFFD84D.toInt(), 0xFFA3FF3D.toInt(), 0xFF00E5B0.toInt(), 0xFF4D7CFF.toInt(),
            0xFFE040FB.toInt(), 0xFFFF8FC7.toInt(), 0xFFB0B8C0.toInt(), 0xFF8B5E3C.toInt()
        )
        val SKIP = setOf("backup", "author", "shuffleAt", "shuffleIdx", "prevLive", "prevStatic")
        val PRESET_SKIP = SKIP + setOf("skin", "accentCustom", "corners", "skinWithTheme", "shuffle", "hud", "uiAnim", "customH", "customS", "customV", "customA", "skinV2", "tutSeen", "tutHide", "tutSteps", "dockSide", "dockGlass", "dockRadius", "dockIcon", "dockAuto", "applyTarget", "wpEnabled")
        val RELOAD_KEYS = setOf("scene", "shapeA", "shapeB", "stamp", "quality", "target", "words", "message", "label", "density", "colorInt", "planetStyle", "ring", "codeText", "holeRings", "giftShape", "heartShape", "galVar", "mxVar", "moon", "modelId", "modelAxis", "asciiImg", "reliefImg", "reliefDepth", "reliefGrid", "reliefMode", "reliefInvert", "reliefSmooth", "reliefColor")
    }
}
