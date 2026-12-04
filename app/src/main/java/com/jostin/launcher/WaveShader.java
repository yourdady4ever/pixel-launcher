package com.jostin.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.os.Build;

/**
 * JostinOS 2.0 · motor gráfico. El fondo de olas completo (cielo, las 6 olas, la luz de las crestas,
 * el viñeteado, el grano y el oscurecido) en un solo shader de la gráfica: una pasada por cuadro en vez de ~11 capas.
 * Solo en Android 13+; si el shader no compila o falla, Backdrop sigue con el dibujo de siempre.
 * Las fórmulas son las mismas de Scenes.Waves, para que se vea igual.
 */
final class WaveShader {
    private static final String SRC =
            "uniform float2 uScene;\n"      // tamaño de la escena (más grande que la pantalla, por la inclinación)
            + "uniform float2 uView;\n"     // tamaño de la vista
            + "uniform float2 uOff;\n"      // corrimiento de la escena dentro de la vista
            + "uniform float uTime;\n"
            + "uniform float uDim;\n"
            + "uniform float uDay;\n"
            + "float hash(float2 p) { return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453); }\n"
            + "half4 main(float2 fc) {\n"
            + "  float2 p = fc - uOff;\n"
            + "  float w = uScene.x, h = uScene.y;\n"
            + "  float3 skyA = mix(float3(0.039, 0.039, 0.043), float3(0.831), uDay);\n"
            + "  float3 skyB = mix(float3(0.118, 0.118, 0.129), float3(0.604), uDay);\n"
            + "  float3 col = mix(skyA, skyB, clamp(p.y / h, 0.0, 1.0));\n"
            + "  float lw = max(1.0, w / 380.0);\n"
            // De la ola de enfrente a la de atrás: cada pixel calcula solo las olas que lo tocan y se detiene
            // en cuanto queda cubierto (antes calculaba las 6 olas en todos los pixeles, incluido el cielo)
            + "  float3 acc = float3(0.0);\n"
            + "  float cover = 0.0;\n"
            + "  for (int j = 0; j < 6; j++) {\n"
            + "    float fi = float(5 - j);\n"
            + "    float base = h * (0.42 + 0.09 * fi);\n"
            + "    float amp1 = h * (0.05 - fi * 0.003);\n"
            + "    float amp2 = h * 0.02;\n"
            + "    if (p.y < base - amp1 - amp2 - lw - 3.0) { continue; }\n"
            + "    float f = fi / 5.0;\n"
            + "    float k1 = 6.2831853 / (w * (1.6 - fi * 0.12));\n"
            + "    float k2 = 6.2831853 / (w * 0.7);\n"
            + "    float yw = base + amp1 * sin(k1 * p.x + uTime * (0.18 + fi * 0.04) + fi * 1.9)\n"
            + "        + amp2 * sin(k2 * p.x - uTime * (0.11 + fi * 0.03) + fi);\n"
            + "    float inside = smoothstep(yw - 1.0, yw + 1.0, p.y);\n"
            + "    float rim = 1.0 - smoothstep(lw * 0.5, lw * 0.5 + 1.2, abs(p.y - yw));\n"
            + "    float r = 0.0;\n"
            + "    if (rim > 0.0) {\n"
            // Luz que recorre la cresta (solo se calcula junto a la orilla)
            + "      float cx = (sin(uTime * 0.12 + fi * 1.3) * 0.5 + 0.5) * w;\n"
            + "      float tri = clamp(1.0 - abs(p.x - cx) / (0.7 * w), 0.0, 1.0);\n"
            + "      float peak = min(0.627, mix(0.133 + fi * 0.031, 0.188 + fi * 0.047, uDay));\n"
            + "      r = peak * tri * rim;\n"
            + "    }\n"
            + "    float aL = inside + (1.0 - inside) * r;\n"
            + "    if (aL <= 0.0) { continue; }\n"
            + "    float3 a = mix(mix(float3(0.235, 0.235, 0.251), float3(0.043, 0.043, 0.047), f),\n"
            + "                   mix(float3(0.769), float3(0.149), f), uDay);\n"
            + "    float3 b = mix(mix(float3(0.071, 0.071, 0.078), float3(0.0), f),\n"
            + "                   mix(float3(0.541), float3(0.020), f), uDay);\n"
            + "    float g = clamp((p.y - (base - h * 0.06)) / (h * 0.41), 0.0, 1.0);\n"
            + "    float3 fill = mix(a, b, g);\n"
            + "    float3 premul = float3(1.0) * r + fill * inside * (1.0 - r);\n"
            + "    acc += (1.0 - cover) * premul;\n"
            + "    cover += (1.0 - cover) * aL;\n"
            + "    if (cover > 0.995) { break; }\n"
            + "  }\n"
            + "  col = acc + (1.0 - cover) * col;\n"
            // Viñeteado, grano y oscurecido (antes eran tres capas a pantalla completa)
            + "  float d = distance(fc, float2(uView.x * 0.5, uView.y * 0.42)) / (max(uView.x, uView.y) * 0.78);\n"
            + "  col = mix(col, float3(0.0), clamp((d - 0.55) / 0.45, 0.0, 1.0) * 0.42);\n"
            + "  float n = hash(floor(fc));\n"
            + "  col = mix(col, float3(n), 0.043);\n"
            + "  col = mix(col, float3(0.0), uDim);\n"
            + "  return half4(col, 1.0);\n"
            + "}\n";

    private static boolean broken;
    private RuntimeShader shader;
    private final Paint paint = new Paint();

    /** ¿Se puede usar en este teléfono? */
    static boolean supported() {
        return Build.VERSION.SDK_INT >= 33 && !broken;
    }

    /** Pinta el fondo completo. Regresa false si no se pudo (entonces se usa el dibujo de siempre). */
    boolean draw(Canvas c, int viewW, int viewH, int sceneW, int sceneH, float offX, float offY, float time, float dim, boolean day) {
        if (!supported()) return false;
        try {
            if (shader == null) {
                shader = new RuntimeShader(SRC);
                paint.setShader(shader);
            }
            shader.setFloatUniform("uScene", sceneW, sceneH);
            shader.setFloatUniform("uView", viewW, viewH);
            shader.setFloatUniform("uOff", offX, offY);
            shader.setFloatUniform("uTime", time);
            shader.setFloatUniform("uDim", dim);
            shader.setFloatUniform("uDay", day ? 1f : 0f);
            c.drawRect(0, 0, viewW, viewH, paint);
            return true;
        } catch (Throwable t) {
            // Un shader que no compila en algún teléfono no debe tumbar inicio: se apaga y se anota una vez
            broken = true;
            shader = null;
            Bitacora.error("Shader de olas", t);
            return false;
        }
    }
}
