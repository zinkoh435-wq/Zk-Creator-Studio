package com.zk.creator;
import android.content.Context;
import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.ScaleAndRotateTransformation;
import androidx.media3.transformer.*;
import java.io.File;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import androidx.media3.common.Effect;

@androidx.media3.common.util.UnstableApi
final class Render {
 static Transformer start(Context c, Uri video, Uri audio, String ratio, boolean mirror, File out, Transformer.Listener listener) {
  List<Effect> effects=new ArrayList<>();
  if(mirror) effects.add(new ScaleAndRotateTransformation.Builder().setScale(-1f,1f).build());
  int w=1080,h=1920;
  if(ratio.equals("16:9")){w=1920;h=1080;}else if(ratio.equals("1:1")){h=1080;}else if(ratio.equals("4:3")){w=1440;h=1080;}
  if(!ratio.equals("Original")) effects.add(Presentation.createForWidthAndHeight(w,h,Presentation.LAYOUT_SCALE_TO_FIT));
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
