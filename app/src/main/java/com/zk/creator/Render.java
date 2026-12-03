package com.zk.creator;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.OverlaySettings;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.ScaleAndRotateTransformation;
import androidx.media3.effect.TextOverlay;
import androidx.media3.transformer.*;
import java.io.File;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import androidx.media3.common.Effect;

@androidx.media3.common.util.UnstableApi
final class Render {
 // Builds a static text overlay anchored in the frame. Coordinates are in
 // OverlaySettings space: (-1,-1) bottom-left, (1,1) top-right, (0,0) center.
 static TextOverlay textOverlay(String text, int sizePx, int opacityPct, float anchorX, float anchorY) {
  SpannableString s = new SpannableString(text);
  s.setSpan(new AbsoluteSizeSpan(sizePx), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  int alpha = Math.max(0, Math.min(255, opacityPct * 255 / 100));
  s.setSpan(new ForegroundColorSpan(Color.argb(alpha, 255, 255, 255)), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  OverlaySettings settings = new OverlaySettings.Builder()
   .setBackgroundFrameAnchor(anchorX, anchorY)
   .setOverlayFrameAnchor(0f, 0f)
   .build();
  return TextOverlay.createStaticTextOverlay(s, settings);
 }
 static Transformer start(Context c, Uri video, Uri audio, String ratio, boolean mirror, boolean blur, int blurBandPct, String title, String watermark, int titleSize, int titleOpacity, File out, Transformer.Listener listener) {
  List<Effect> effects=new ArrayList<>();
  if(mirror) effects.add(new ScaleAndRotateTransformation.Builder().setScale(-1f,1f).build());
  // Blur runs on the source frame before any letterboxing, so the band
  // tracks the burned-in subtitle area of the original picture. Two passes
  // for a stronger blur. Any failure here must not block the render.
  if(blur) {
   try {
    float bf=blurBandPct/100f;
    effects.add(new BlurRegion(bf));
    effects.add(new BlurRegion(bf));
   } catch (Throwable ignored) {}
  }
  int w=1080,h=1920;
  if(ratio.equals("16:9")){w=1920;h=1080;}else if(ratio.equals("1:1")){h=1080;}else if(ratio.equals("4:3")){w=1440;h=1080;}
  if(!ratio.equals("Original")) effects.add(Presentation.createForWidthAndHeight(w,h,Presentation.LAYOUT_SCALE_TO_FIT));
  List<androidx.media3.effect.TextureOverlay> overlays=new ArrayList<>();
  if(title!=null&&!title.trim().isEmpty()) overlays.add(textOverlay(title.trim(),titleSize,titleOpacity,0f,0.88f));
  if(watermark!=null&&!watermark.trim().isEmpty()) overlays.add(textOverlay(watermark.trim(),Math.max(20,titleSize/2),70,0.8f,-0.9f));
  if(!overlays.isEmpty()) effects.add(new OverlayEffect(overlays));
  EditedMediaItem v=new EditedMediaItem.Builder(MediaItem.fromUri(video)).setRemoveAudio(audio!=null).setEffects(new Effects(Collections.emptyList(),effects)).build();
  EditedMediaItemSequence vs=new EditedMediaItemSequence(java.util.Collections.singletonList(v));
  Composition composition;
  if(audio==null) composition=new Composition.Builder(java.util.Collections.singletonList(vs)).build();
  else {
   EditedMediaItem a=new EditedMediaItem.Builder(MediaItem.fromUri(audio)).setRemoveVideo(true).build();
   EditedMediaItemSequence as=new EditedMediaItemSequence(java.util.Collections.singletonList(a));
   composition=new Composition.Builder(java.util.Arrays.asList(vs,as)).build();
  }
  Transformer t=new Transformer.Builder(c).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(listener).build();
  t.start(composition,out.getAbsolutePath());return t;
 }
}
