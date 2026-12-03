package com.zk.creator;

import android.content.Context;
import android.opengl.GLES20;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.GlUtil;
import androidx.media3.common.util.Size;
import androidx.media3.effect.BaseGlShaderProgram;
import androidx.media3.effect.GlEffect;
import androidx.media3.effect.GlShaderProgram;
import androidx.media3.effect.PassthroughShaderProgram;

// Blurs only a rectangular band at the bottom of the frame (where burned-in
// subtitles usually sit), leaving the rest of the picture sharp. Implemented
// as a custom GlEffect whose fragment shader runs a 5x5 Gaussian-weighted
// multi-tap blur inside the band, with a feathered top edge. If the shader
// program cannot be created at runtime, toGlShaderProgram falls back to a
// passthrough so the render still completes without blur.
@androidx.media3.common.util.UnstableApi
final class BlurRegion implements GlEffect {
 private final float bandFraction; // 0.10 .. 0.40 of frame height, from the bottom

 BlurRegion(float bandFraction) {
  this.bandFraction = Math.max(0.02f, Math.min(0.6f, bandFraction));
 }

 @Override public GlShaderProgram toGlShaderProgram(Context context, boolean useHdr) {
  try {
   return new BlurShaderProgram(bandFraction);
  } catch (Exception e) {
   // Never fail the whole render because of the blur: pass frames through.
   return new PassthroughShaderProgram();
  }
 }

 @Override public boolean isNoOp(int inputWidth, int inputHeight) {
  return bandFraction <= 0.02f;
 }

 private static final String VERTEX_SHADER =
  "#version 100\n"
  + "attribute vec4 aFramePosition;\n"
  + "uniform mat4 uTransformationMatrix;\n"
  + "uniform mat4 uTexTransformationMatrix;\n"
  + "varying vec2 vTexSamplingCoord;\n"
  + "void main() {\n"
  + "  gl_Position = uTransformationMatrix * aFramePosition;\n"
  + "  vec4 texturePosition = vec4(aFramePosition.x * 0.5 + 0.5,\n"
  + "                              aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);\n"
  + "  vTexSamplingCoord = (uTexTransformationMatrix * texturePosition).xy;\n"
  + "}\n";

 private static final String FRAGMENT_SHADER =
  "#version 100\n"
  + "precision highp float;\n"
  + "uniform sampler2D uTexSampler;\n"
  + "uniform vec2 uTexSize;\n"
  + "uniform float uBandFraction;\n"
  + "uniform float uBlurStep;\n"
  + "varying vec2 vTexSamplingCoord;\n"
  + "void main() {\n"
  + "  vec4 center = texture2D(uTexSampler, vTexSamplingCoord);\n"
  + "  float feather = 0.02;\n"
  + "  float inBand = 1.0 - smoothstep(uBandFraction - feather,\n"
  + "                                  uBandFraction + 0.004,\n"
  + "                                  vTexSamplingCoord.y);\n"
  + "  if (inBand <= 0.001) {\n"
  + "    gl_FragColor = center;\n"
  + "    return;\n"
  + "  }\n"
  + "  vec2 texelStep = vec2(1.0 / uTexSize.x, 1.0 / uTexSize.y) * uBlurStep;\n"
  + "  vec3 sum = vec3(0.0);\n"
  + "  float wsum = 0.0;\n"
  + "  for (int i = -2; i <= 2; i++) {\n"
  + "    for (int j = -2; j <= 2; j++) {\n"
  + "      vec2 off = vec2(float(i), float(j));\n"
  + "      float w = exp(-0.5 * dot(off, off) / 1.4);\n"
  + "      sum += texture2D(uTexSampler, vTexSamplingCoord + off * texelStep).rgb * w;\n"
  + "      wsum += w;\n"
  + "    }\n"
  + "  }\n"
  + "  vec3 blurred = sum / wsum;\n"
  + "  gl_FragColor = vec4(mix(center.rgb, blurred, inBand), center.a);\n"
  + "}\n";

 private static final class BlurShaderProgram extends BaseGlShaderProgram {
  private final GlProgram glProgram;
  private final float bandFraction;
  private int width = 1;
  private int height = 1;

  BlurShaderProgram(float bandFraction) throws VideoFrameProcessingException {
   super(/* useHdr= */ false, /* capacity= */ 1);
   this.bandFraction = bandFraction;
   try {
    glProgram = new GlProgram(VERTEX_SHADER, FRAGMENT_SHADER);
   } catch (GlUtil.GlException e) {
    throw new VideoFrameProcessingException(e);
   }
  }

  @Override public Size configure(int inputWidth, int inputHeight) {
   width = Math.max(1, inputWidth);
   height = Math.max(1, inputHeight);
   return new Size(inputWidth, inputHeight);
  }

  @Override public void drawFrame(int inputTexId, long presentationTimeUs)
   throws VideoFrameProcessingException {
   try {
    glProgram.use();
    glProgram.setBufferAttribute(
     "aFramePosition", GlUtil.getNormalizedCoordinateBounds(), /* size= */ 4);
    glProgram.setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix());
    glProgram.setFloatsUniform("uTexTransformationMatrix", GlUtil.create4x4IdentityMatrix());
    glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, /* unit= */ 0);
    glProgram.setFloatsUniform("uTexSize", new float[] {width, height});
    glProgram.setFloatUniform("uBandFraction", bandFraction);
    float step = Math.max(1.5f, Math.min(6f, height / 200f));
    glProgram.setFloatUniform("uBlurStep", step);
    glProgram.bindAttributesAndUniforms();
    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, /* first= */ 0, /* count= */ 4);
   } catch (GlUtil.GlException e) {
    throw new VideoFrameProcessingException(e, presentationTimeUs);
   }
  }

  @Override public void release() {
   try { super.release(); } catch (Exception ignored) {}
   try { glProgram.delete(); } catch (Exception ignored) {}
  }
 }
}
