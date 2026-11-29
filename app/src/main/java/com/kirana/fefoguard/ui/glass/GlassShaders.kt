package com.kirana.fefoguard.ui.glass

/**
 * AGSL sources (API 33+). Kept as Kotlin string constants so there is no raw-resource loading on
 * the draw path and the source ships with the code that sets its uniforms.
 *
 * Coordinate spaces
 *  - The shader runs over a padded slice of the backdrop. `fc` is a pixel in that slice.
 *  - `uOrigin` is where the glass bounds start inside the slice (= the padding).
 *  - Every blob rect, the touch point and the burst are in *glass-local* px: p = fc - uOrigin.
 *
 * Material model (per pixel)
 *  1. Shape: signed distance to a smooth union (polynomial smooth-min) of up to five rounded
 *     rects ("blobs"). One blob = an ordinary capsule. Several = droplets that bridge when they
 *     come within `uMerge` of each other (the dock's metaball coalescence).
 *  2. Refraction: inside a band of `uLens` px along the rim, the backdrop is sampled from further
 *     out along the surface normal with a circular lens profile, so the rim bends the world
 *     behind it while the middle stays flat and readable. Red and blue are sampled at slightly
 *     different offsets (chromatic fringing), strongest exactly at the edge.
 *  3. Body: saturation lift, adaptive tint, a faint inner shadow on the side away from the light.
 *  4. Light: a thin rim highlight whose brightness follows the light direction (device tilt) and
 *     concentrates near the touch point; a burst ring radiates from the touch point on press.
 *  5. Shadow: a soft contact shadow below the union, drawn into the padding.
 *
 * Per-blob strength (`uS*`) scales refraction, light and tint: a menu blob that is still
 * condensing has low strength, so it *materialises* rather than fading in.
 */
internal object GlassShaders {
    /** Number of blob slots in [LIQUID_GLASS]. Unused slots are parked far away. */
    const val BLOB_SLOTS = 5

    /** Where unused blobs are parked (glass-local px). Far enough to never influence the union. */
    const val PARKED = -100000f

    const val LIQUID_GLASS = """
uniform shader content;     // blurred backdrop slice (padded)

uniform float2 uOrigin;     // glass bounds origin inside the slice, px
uniform float4 uB0;         // blob rects: left, top, right, bottom (glass-local px)
uniform float4 uB1;
uniform float4 uB2;
uniform float4 uB3;
uniform float4 uB4;
uniform float4 uRadA;       // corner radii of blobs 0..3
uniform float  uRadB;       // corner radius of blob 4
uniform float4 uStrA;       // materialisation strength of blobs 0..3 (0..1)
uniform float  uStrB;       // strength of blob 4
uniform float  uMerge;      // smooth-union radius k, px (bridges form when gap < k / 2)

uniform float  uLens;       // width of the refracting rim band, px
uniform float  uRefract;    // displacement at the very rim, px
uniform float  uDisperse;   // chromatic split (0 = none)
uniform float  uSaturation; // saturation multiplier (1 = unchanged)
uniform float4 uTint;       // premultiplied body tint
uniform float4 uAccent;     // premultiplied accent tint (buttons), over the body tint

uniform float2 uLight;      // unit light direction (screen space, y down)
uniform float  uSpecular;   // rim light intensity
uniform float  uRimWidth;   // rim light falloff, px (wider = softer, used while materialising)
uniform float2 uTouch;      // touch point (glass-local px); x < -1000 means none
uniform float  uBurst;      // burst progress 0..1 (1 = finished)
uniform float  uBurstRadius;// how far the burst ring travels, px

uniform float  uShadow;     // contact shadow opacity
uniform float  uShadowBlur; // shadow softness, px
uniform float  uShadowY;    // shadow drop, px

float sdRoundRect(float2 p, float4 r, float rad) {
    float2 c = float2(r.x + r.z, r.y + r.w) * 0.5;
    float2 hs = max(float2(r.z - r.x, r.w - r.y) * 0.5, float2(0.0));
    float k = min(rad, min(hs.x, hs.y));
    float2 q = abs(p - c) - (hs - float2(k));
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - k;
}

// Polynomial smooth minimum (Inigo Quilez). Exactly min() when the shapes are >= k apart.
float smin(float a, float b, float k) {
    float h = max(k - abs(a - b), 0.0) / k;
    return min(a, b) - h * h * k * 0.25;
}

float field(float2 p) {
    float k = max(uMerge, 0.001);
    float d = sdRoundRect(p, uB0, uRadA.x);
    d = smin(d, sdRoundRect(p, uB1, uRadA.y), k);
    d = smin(d, sdRoundRect(p, uB2, uRadA.z), k);
    d = smin(d, sdRoundRect(p, uB3, uRadA.w), k);
    d = smin(d, sdRoundRect(p, uB4, uRadB), k);
    return d;
}

// Strength of the nearest blob, softly blended across bridges.
float strengthAt(float2 p) {
    float k = max(uMerge, 1.0);
    float d0 = sdRoundRect(p, uB0, uRadA.x);
    float d1 = sdRoundRect(p, uB1, uRadA.y);
    float d2 = sdRoundRect(p, uB2, uRadA.z);
    float d3 = sdRoundRect(p, uB3, uRadA.w);
    float d4 = sdRoundRect(p, uB4, uRadB);
    float m = min(min(min(d0, d1), min(d2, d3)), d4);
    float w0 = exp(-(d0 - m) / k);
    float w1 = exp(-(d1 - m) / k);
    float w2 = exp(-(d2 - m) / k);
    float w3 = exp(-(d3 - m) / k);
    float w4 = exp(-(d4 - m) / k);
    float s = w0 * uStrA.x + w1 * uStrA.y + w2 * uStrA.z + w3 * uStrA.w + w4 * uStrB;
    return s / (w0 + w1 + w2 + w3 + w4);
}

half4 main(float2 fc) {
    float2 p = fc - uOrigin;
    float d = field(p);

    // Soft contact shadow below the shape (only visible outside it).
    float ds = field(p - float2(0.0, uShadowY));
    float shadowA = uShadow * (1.0 - smoothstep(-uShadowBlur * 0.25, uShadowBlur, ds));
    float coverage = clamp(0.5 - d, 0.0, 1.0);
    if (coverage <= 0.0) {
        return half4(0.0, 0.0, 0.0, shadowA);
    }

    float s = clamp(strengthAt(p), 0.0, 1.0);

    // Surface normal from the field gradient (central differences).
    float2 g = float2(field(p + float2(1.0, 0.0)) - field(p - float2(1.0, 0.0)),
                      field(p + float2(0.0, 1.0)) - field(p - float2(0.0, 1.0)));
    float2 n = g / max(length(g), 0.0001);

    // Lens: circular profile across the rim band, flat in the middle.
    float e = max(-d, 0.0);
    float t = clamp(1.0 - e / max(uLens, 1.0), 0.0, 1.0);
    float bend = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    float2 off = n * (uRefract * bend * s);
    float split = uDisperse * s;

    float4 mid = float4(content.eval(fc + off));
    float red = float4(content.eval(fc + off * (1.0 + split))).r;
    float blue = float4(content.eval(fc + off * (1.0 - split))).b;
    float a = mid.a;
    float3 col = min(float3(red, mid.g, blue), float3(a));

    // Saturation lift (premultiplied space is fine for a luminance-preserving mix).
    float l = dot(col, float3(0.2126, 0.7152, 0.0722));
    col = clamp(mix(float3(l), col, mix(1.0, uSaturation, s)), float3(0.0), float3(a));

    // Body tint, then accent tint, both scaled by materialisation.
    float ta = uTint.a * s;
    col = col * (1.0 - ta) + uTint.rgb * s;
    a = a * (1.0 - ta) + ta;
    float aa = uAccent.a * s;
    col = col * (1.0 - aa) + uAccent.rgb * s;
    a = a * (1.0 - aa) + aa;

    // Depth: faint inner shadow on the side facing away from the light.
    float away = 0.5 + 0.5 * dot(n, -uLight);
    float inner = (1.0 - smoothstep(0.0, 14.0, e)) * 0.12 * away * s;
    col *= (1.0 - inner);

    // Rim light: bright on the lit side, a softer bounce on the far side, pooled near the finger.
    float rim = exp(-e / max(uRimWidth, 0.5));
    float facing = pow(max(dot(n, uLight), 0.0), 1.6);
    float bounce = 0.28 * pow(max(dot(n, -uLight), 0.0), 2.0);
    float near = 0.0;
    float burst = 0.0;
    if (uTouch.x > -1000.0) {
        float dist = length(p - uTouch);
        near = exp(-dist / 70.0) * (1.0 - uBurst); // pools while the burst is alive, then fades
        float radius = uBurst * uBurstRadius;
        float fade = 1.0 - uBurst;
        float rd = (dist - radius) / 22.0;
        float ring = exp(-rd * rd);
        burst = (ring * 0.30 + exp(-dist / (36.0 + 140.0 * uBurst)) * 0.26) * fade * fade;
    }
    float light = uSpecular * s * (rim * (0.30 + facing + bounce + 0.75 * near) + burst);
    col = col + (float3(a) - col) * clamp(light, 0.0, 1.0);

    float4 glass = float4(col, a) * coverage;
    float4 shadow = float4(0.0, 0.0, 0.0, shadowA) * (1.0 - coverage);
    return half4(glass + shadow);
}
"""
}
