package ru.oldym;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class MainActivity extends Activity {
    private static final int ACCENT_INK=0xff181818;
    private int INK, MUTED, PAPER, YELLOW, LINE, PRESSED, ART, PROGRESS_DARK, PROGRESS_LIGHT;
    private Context widgetContext;
    private volatile UiPrefs.Strings uiStrings;
    private String systemLanguage="";
    private boolean dark;
    private String label(int id, Object... args){return uiStrings.text(id,args);}
    private void applyAppearance(){
        java.util.Locale system=getResources().getConfiguration().locale;
        systemLanguage=system==null?"":system.getLanguage();
        uiStrings=new UiPrefs.Strings(this);
        dark=UiPrefs.dark(this);
        widgetContext=new ContextThemeWrapper(this,dark?android.R.style.Theme:android.R.style.Theme_Light);
        INK=dark?0xfff2f2f2:getResources().getColor(R.color.ink);
        MUTED=dark?0xffbcbcbc:getResources().getColor(R.color.muted);
        PAPER=dark?0xff191919:getResources().getColor(R.color.paper);
        YELLOW=getResources().getColor(R.color.accent);
        LINE=dark?0xff414141:0xffd2d2d2;
        PRESSED=dark?0xff4d4218:0xffffec80;
        ART=dark?0xff343434:0xffd6d6d6;
        PROGRESS_DARK=dark?0xff414141:0xffb8b8b8;
        PROGRESS_LIGHT=dark?0xff606060:0xffd8d8d8;
        getWindow().setBackgroundDrawable(new ColorDrawable(PAPER));
    }
    private AlertDialog.Builder dialog(){return new AlertDialog.Builder(widgetContext);}
    private void chooseTheme(final boolean beforeLogin){
        String[] choices={label(R.string.theme_light),label(R.string.theme_dark)};
        dialog().setTitle(label(R.string.theme_title))
            .setSingleChoiceItems(choices,UiPrefs.dark(this)?1:0,new DialogInterface.OnClickListener(){
                public void onClick(DialogInterface d,int which){
                    d.dismiss();
                    if(UiPrefs.dark(MainActivity.this)!=(which==1)){
                        UiPrefs.edit(MainActivity.this).putBoolean("dark",which==1).commit();
                        refreshAppearance(beforeLogin);
                    }
                }
            }).setNegativeButton(label(R.string.ui_037),null).show();
    }
    private void chooseLanguage(final boolean beforeLogin){
        String[] choices=UiPrefs.NAMES.clone();
        choices[0]=label(R.string.language_system);
        dialog().setTitle(label(R.string.language_title))
            .setSingleChoiceItems(choices,UiPrefs.selected(this),new DialogInterface.OnClickListener(){
                public void onClick(DialogInterface d,int which){
                    d.dismiss();
                    if(UiPrefs.selected(MainActivity.this)!=which){
                        UiPrefs.edit(MainActivity.this).putString("language",UiPrefs.CODES[which]).commit();
                        refreshAppearance(beforeLogin);
                    }
                }
            }).setNegativeButton(label(R.string.ui_037),null).show();
    }
    private void refreshAppearance(boolean beforeLogin){
        applyAppearance();
        if(service!=null)service.refreshNotificationLanguage();
        if(beforeLogin)welcome();else settings();
    }
    private void appearanceItems(LinearLayout list,final boolean beforeLogin){
        item(list,"◐",label(R.string.theme_title),label(UiPrefs.dark(this)?R.string.theme_dark:R.string.theme_light),new Runnable(){
            public void run(){chooseTheme(beforeLogin);}
        });
        int index=UiPrefs.selected(this);
        item(list,"Aa",label(R.string.language_title),index==0?label(R.string.language_system):UiPrefs.NAMES[index],new Runnable(){
            public void run(){chooseLanguage(beforeLogin);}
        });
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(playerScroll!=null)playerScroll.requestLayout();
        if("player".equals(screen)&&playerOrientation!=0&&config.orientation!=playerOrientation){player();return;}
        if(UiPrefs.selected(this)!=0)return;
        String currentLanguage=config.locale==null?"":config.locale.getLanguage();
        if(!currentLanguage.equals(systemLanguage)){
            systemLanguage=currentLanguage;
            uiStrings=new UiPrefs.Strings(this);
            if(service!=null)service.refreshNotificationLanguage();
            if("welcome".equals(screen))welcome();
            else if("settings".equals(screen))settings();
            else if("player".equals(screen))player();
            else if("search".equals(screen))search();
            else home();
        }
    }
    private final Handler handler=new Handler();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService downloads=Executors.newSingleThreadExecutor();
    private CoverLoader covers;
    private TrackAdapter trackAdapter;
    private ListView trackList;
    private LikesCache.State likesState;
    private boolean likesBusy;
    private Button moreLikes,moreSearch,moreWave,nowLike;
    private boolean searchBusy,waveBusy;
    private final HashSet<String> likedTrackIds=new HashSet<String>();
    private boolean likedIdsLoaded,likeStateKnown,likeBusy;
    private String likeTrackId="",likeBusyTrackId="";
    private LinearLayout root,body,mini;
    private TextView heading,subheading,miniTitle,miniDetail,nowStatus,elapsed,total;
    private PlaybackButton miniPlay,nowPlay,prevButton,nextButton;
    private ScrollView playerScroll,sectionScroll;
    private EditText searchField;
    private JSONArray renderedPlaylists;
    private String playlistOwner="",playlistKind="";
    private int restorePlayerScroll=-1;
    private int playerOrientation;
    private int skipFeedbackKind=-1;
    private long skipFeedbackUntil;
    private SeekBar seek;
    private ImageView nowCover;
    private String screen="home",uid="",login="",listTitle="",query="";
    private String playerReturnScreen="",playerReturnTitle="",playerReturnOwner="",playerReturnKind="",playerReturnDraft;
    private ArrayList<Api.Track> playerReturnTracks;
    private JSONArray playerReturnPlaylists,lastPlaylists;
    private boolean playerReturnOffline;
    private int playerReturnSearchPage,playerReturnRow,playerReturnTop;
    private ArrayList<Api.Track> visible=new ArrayList<Api.Track>();
    private int screenVersion,searchPage;
    private PlayerService service;
    private boolean bound,destroyed,dragging;
    private int authSession;
    private AlertDialog deviceDialog;
    private final HashSet<String> downloading=new HashSet<String>();
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder binder){
            service=((PlayerService.LocalBinder)binder).service();bound=true;service.changed=changed;
            if("player".equals(screen)&&nowPlay==null)player();else updatePlayer();
        }
        public void onServiceDisconnected(ComponentName name){bound=false;service=null;}
    };
    private final Runnable changed=new Runnable(){public void run(){updatePlayer();}};
    private final Runnable ticker=new Runnable(){public void run(){if(!destroyed){updatePlayer();handler.postDelayed(this,700);}}};
    public void onCreate(Bundle state){
        super.onCreate(state);requestWindowFeature(Window.FEATURE_NO_TITLE);
        CrashLog.install(getApplicationContext());
        covers=new CoverLoader(this);
        applyAppearance();
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        uid=prefs().getString("uid","");login=prefs().getString("login","");
        Intent intent=new Intent(this,PlayerService.class);startService(intent);bindService(intent,connection,Context.BIND_AUTO_CREATE);
        if(uid.length()>0&&prefs().getString("token","").length()>0){restoreScreen(state);}else{welcome();}
        handler.post(ticker);
        final String crash=CrashLog.consume(this);
        if(crash!=null)handler.post(new Runnable(){public void run(){if(!destroyed)dialog().setTitle(label(R.string.crash_title)).setMessage(crash).setPositiveButton(label(R.string.crash_copy),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int which){((android.text.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setText(crash);}}).setNegativeButton(label(R.string.ui_006),null).show();}});
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putString("nav.uid",uid);
        state.putString("nav.screen",screen);
        state.putString("nav.query",query);
        if(searchField!=null){
            state.putString("nav.draft",searchField.getText().toString());
            state.putInt("nav.cursor",searchField.getSelectionEnd());
        }
        ScrollView scroll=playerScroll!=null?playerScroll:sectionScroll;
        if(scroll!=null)state.putInt("nav.y",scroll.getScrollY());
        else if("player".equals(screen)&&restorePlayerScroll>=0)state.putInt("nav.y",restorePlayerScroll);
        if(trackList!=null){
            state.putInt("nav.row",trackList.getFirstVisiblePosition());
            View first=trackList.getChildAt(0);
            if(first!=null)state.putInt("nav.top",first.getTop());
        }
        if("playlists".equals(screen)){
            saveListSnapshot(state,renderedPlaylists);
        }else if("tracks".equals(screen)){
            String source=playlistKind.length()>0?"playlist":(listTitle.equals(label(R.string.wave_title))?"wave":"search");
            state.putString("nav.source",source);
            state.putString("nav.title",listTitle);
            state.putString("nav.owner",playlistOwner);
            state.putString("nav.kind",playlistKind);
            state.putInt("nav.page",searchPage);
            if(visible.size()<=400){
                JSONArray data=new JSONArray();for(Api.Track t:visible)data.put(t.json);
                saveListSnapshot(state,data);
            }
        }
    }
    // Keep binder state small; if the snapshot is too big, reload the same section instead.
    private void saveListSnapshot(Bundle state,JSONArray list){
        if(list==null||list.length()>400)return;
        try{
            String json=list.toString();if(json==null||json.length()>512*1024)return;
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            java.util.zip.GZIPOutputStream gzip=new java.util.zip.GZIPOutputStream(bytes);
            try{gzip.write(json.getBytes("UTF-8"));}finally{gzip.close();}
            if(bytes.size()<=96*1024)state.putByteArray("nav.list",bytes.toByteArray());
        }catch(IOException ignored){}
    }
    private JSONArray readListSnapshot(Bundle state){
        byte[] snapshot=state.getByteArray("nav.list");if(snapshot==null)return null;
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            java.util.zip.GZIPInputStream gzip=new java.util.zip.GZIPInputStream(new ByteArrayInputStream(snapshot));
            try{
                byte[] buffer=new byte[4096];int count;
                while((count=gzip.read(buffer))!=-1){
                    if(bytes.size()+count>1536*1024)return null;
                    bytes.write(buffer,0,count);
                }
            }finally{gzip.close();}
            return new JSONArray(new String(bytes.toByteArray(),"UTF-8"));
        }catch(Exception ignored){return null;}
    }
    private void restorePosition(Bundle state){
        if(state==null)return;
        if(trackList!=null&&trackList.getCount()>0){
            int row=Math.max(0,Math.min(state.getInt("nav.row"),trackList.getCount()-1));
            trackList.setSelectionFromTop(row,state.getInt("nav.top"));
        }
        final ScrollView scroll=sectionScroll;
        if(scroll!=null){
            final int y=state.getInt("nav.y");
            if(y>0)scroll.post(new Runnable(){public void run(){scroll.scrollTo(0,y);}});
        }
    }
    private void restoreScreen(final Bundle state){
        if(state==null||!uid.equals(state.getString("nav.uid"))){home();return;}
        String savedQuery=state.getString("nav.query");query=savedQuery==null?"":savedQuery;
        String page=state.getString("nav.screen");
        if("search".equals(page)){
            search();String draft=state.getString("nav.draft");
            if(draft!=null){searchField.setText(draft);searchField.setSelection(Math.max(0,Math.min(draft.length(),state.getInt("nav.cursor"))));}
        }else if("settings".equals(page)){settings();restorePosition(state);}
        else if("offline".equals(page)){offline();restorePosition(state);}
        else if("likes".equals(page)){loadLikes(state);}
        else if("playlists".equals(page)){
            JSONArray data=readListSnapshot(state);
            if(data!=null)try{renderPlaylists(data);restorePosition(state);return;}catch(JSONException ignored){}
            loadPlaylists(state);
        }else if("tracks".equals(page)){restoreTracks(state);}
        else if("player".equals(page)){restorePlayerScroll=state.getInt("nav.y");player();}
        else{home();restorePosition(state);}
    }
    private void restoreTracks(final Bundle state){
        final String source=state.getString("nav.source");
        final String owner=state.getString("nav.owner"),kind=state.getString("nav.kind");
        final String savedTitle=state.getString("nav.title"),request=query;
        final String title="wave".equals(source)?label(R.string.wave_title):
            ("search".equals(source)?label(R.string.ui_049)+request:(savedTitle==null?label(R.string.ui_022):savedTitle));
        JSONArray tracks=readListSnapshot(state);
        if(tracks!=null)try{
            ArrayList<Api.Track> restored=Api.tracks(tracks);
            showTracks(title,restored,false);searchPage=state.getInt("nav.page");
            if("playlist".equals(source)){playlistOwner=owner==null?"":owner;playlistKind=kind==null?"":kind;}
            if("wave".equals(source))subheading.setText(label(R.string.wave_loaded));
            restorePosition(state);return;
        }catch(Exception ignored){}
        screen="tracks";listTitle=title;shell(title,"","library");
        visible=new ArrayList<Api.Track>();
        if("playlist".equals(source)){playlistOwner=owner==null?"":owner;playlistKind=kind==null?"":kind;}
        if(!"wave".equals(source)&&!"search".equals(source)&&(owner==null||kind==null||kind.length()==0))return;
        final Api client=api();
        task(new Task(){public Object run()throws Exception{
            if("wave".equals(source))return client.myWave();
            if("search".equals(source))return client.search(request,0);
            return client.playlist(owner,kind);
        }},new Done(){@SuppressWarnings("unchecked") public void run(Object result){
            showTracks(title,(ArrayList<Api.Track>)result,false);searchPage=0;
            if("playlist".equals(source)){playlistOwner=owner;playlistKind=kind;}
            if("wave".equals(source))subheading.setText(label(R.string.wave_loaded));
            restorePosition(state);
        }});
    }
    private android.content.SharedPreferences prefs(){return getSharedPreferences("account",0);}
    private Api api(){return new Api(prefs().getString("token",""));}
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private void bold(TextView t){t.setTypeface(t.getTypeface(),Typeface.BOLD);}
    private GradientDrawable fill(int top,int bottom){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{top,bottom});return g;}
    private StateListDrawable press(int normal,int active){StateListDrawable d=new StateListDrawable();d.addState(new int[]{android.R.attr.state_pressed},new ColorDrawable(active));d.addState(new int[0],new ColorDrawable(normal));return d;}
    private Button button(String title,final Runnable action){Button b=new Button(widgetContext);b.setText(title);b.setTextSize(16);b.setOnClickListener(new View.OnClickListener(){public void onClick(View v){action.run();}});return b;}
    private PlaybackButton playbackButton(int size,int iconColor,int feedbackColor,final Runnable action){
        PlaybackButton b=new PlaybackButton(widgetContext,dp(size),iconColor,feedbackColor,dp(4));
        b.setOnClickListener(new View.OnClickListener(){public void onClick(View v){action.run();}});
        return b;
    }
    private void setPlayIcon(PlaybackButton b,boolean playing){
        b.setIcon(playing?PlaybackIcons.PAUSE:PlaybackIcons.PLAY);
        b.setContentDescription(label(playing?R.string.player_paused:R.string.ui_030));
    }
    private PlaybackButton skipButton(final int kind){
        PlaybackButton b=playbackButton(28,dark?0xffffffff:INK,PRESSED,new Runnable(){public void run(){skipTrack(kind);}});
        b.setBackgroundDrawable(null);
        b.setIcon(kind);
        if(kind==skipFeedbackKind)b.showFeedbackUntil(skipFeedbackUntil);
        return b;
    }
    private void skipTrack(int kind){
        if(service==null)return;
        skipFeedbackKind=kind;
        skipFeedbackUntil=SystemClock.uptimeMillis()+200;
        if(prevButton!=null)prevButton.showFeedbackUntil(kind==PlaybackIcons.PREVIOUS?skipFeedbackUntil:0);
        if(nextButton!=null)nextButton.showFeedbackUntil(kind==PlaybackIcons.NEXT?skipFeedbackUntil:0);
        if(kind==PlaybackIcons.PREVIOUS)service.previous();else service.next();
        updatePlayer();
    }
    private void divider(LinearLayout parent){View v=new View(this);v.setBackgroundColor(LINE);parent.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private void shell(String title,String subtitle,String active){
        screenVersion++;nowPlay=null;prevButton=null;nextButton=null;playerScroll=null;nowCover=null;nowStatus=null;seek=null;nowLike=null;likeTrackId="";likeStateKnown=false;
        if(covers!=null)covers.cancelPending();
        trackAdapter=null;trackList=null;moreLikes=null;moreSearch=null;moreWave=null;
        sectionScroll=null;searchField=null;renderedPlaylists=null;playlistOwner="";playlistKind="";
        if(!"player".equals(screen))restorePlayerScroll=-1;
        root=column();root.setBackgroundColor(PAPER);setContentView(root);
        LinearLayout bar=row();bar.setPadding(dp(10),0,dp(7),0);bar.setBackgroundDrawable(fill(0xff282828,0xff171717));
        View back;
        if("home".equals(active)){
            ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.logo);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);back=logo;
        }else{
            TextView arrow=text("‹",32,YELLOW);arrow.setGravity(Gravity.CENTER);back=arrow;
        }
        bar.addView(back,new LinearLayout.LayoutParams(dp(36),-1));
        back.setOnClickListener(new View.OnClickListener(){public void onClick(View v){goBack();}});
        LinearLayout labels=column();labels.setGravity(Gravity.CENTER_VERTICAL);
        heading=text(title,20,0xfff5f5f5);subheading=text(subtitle,12,0xffbdbdbd);labels.addView(heading);labels.addView(subheading);
        if(subtitle.length()==0)subheading.setVisibility(View.GONE);
        bar.addView(labels,new LinearLayout.LayoutParams(0,-1,1));
        root.addView(bar,new LinearLayout.LayoutParams(-1,dp(55)));
        if(!"player".equals(active)){
            LinearLayout tabs=row();String[] names={label(R.string.ui_001),label(R.string.ui_002),label(R.string.ui_003)};
            for(int i=0;i<3;i++){
                final int tab=i;boolean selected=(i==0&&"home".equals(active))||(i==1&&"search".equals(active))||(i==2&&"settings".equals(active));
                TextView t=text(names[i],13,selected?ACCENT_INK:0xffdddddd);t.setGravity(Gravity.CENTER);t.setBackgroundDrawable(selected?new ColorDrawable(YELLOW):fill(0xff454545,0xff303030));
                tabs.addView(t,new LinearLayout.LayoutParams(0,dp(42),1));
                t.setOnClickListener(new View.OnClickListener(){public void onClick(View v){if(tab==0)home();else if(tab==1)search();else settings();}});
            }
            root.addView(tabs);
        }
        body=column();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        mini=row();mini.setPadding(dp(12),dp(5),dp(5),dp(5));mini.setBackgroundColor(0xff252525);
        LinearLayout info=column();miniTitle=text("",14,0xffeeeeee);bold(miniTitle);miniTitle.setSingleLine(true);miniDetail=text("",11,0xffbbbbbb);miniDetail.setSingleLine(true);info.addView(miniTitle);info.addView(miniDetail);
        mini.addView(info,new LinearLayout.LayoutParams(0,-2,1));info.setOnClickListener(new View.OnClickListener(){public void onClick(View v){openPlayer();}});
        miniPlay=playbackButton(20,ACCENT_INK,0,new Runnable(){public void run(){if(service!=null)service.toggle();}});
        miniPlay.setBackgroundDrawable(new ColorDrawable(YELLOW));
        setPlayIcon(miniPlay,service!=null&&service.isPlaying());mini.addView(miniPlay,new LinearLayout.LayoutParams(dp(54),dp(44)));
        root.addView(mini);updatePlayer();
    }
    private TextView note(String value){TextView t=text(value,14,MUTED);t.setPadding(dp(16),dp(14),dp(16),dp(14));t.setLineSpacing(dp(3),1);body.addView(t);return t;}
    private void item(LinearLayout parent,String icon,String title,String detail,final Runnable action){
        LinearLayout r=row();r.setPadding(dp(14),dp(13),dp(12),dp(13));r.setMinimumHeight(dp(72));r.setBackgroundDrawable(press(PAPER,PRESSED));
        TextView symbol=text(icon,27,MUTED);symbol.setGravity(Gravity.CENTER);r.addView(symbol,new LinearLayout.LayoutParams(dp(36),dp(40)));
        LinearLayout labels=column();labels.setPadding(dp(12),0,0,0);TextView t=text(title,19,INK);labels.addView(t);
        if(detail.length()>0)labels.addView(text(detail,13,MUTED));r.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        r.addView(text("›",30,MUTED),new LinearLayout.LayoutParams(dp(18),-2));parent.addView(r);divider(parent);
        r.setOnClickListener(new View.OnClickListener(){public void onClick(View v){action.run();}});
    }
    private LinearLayout scroll(){sectionScroll=new ScrollView(widgetContext);LinearLayout list=column();sectionScroll.addView(list);body.addView(sectionScroll,new LinearLayout.LayoutParams(-1,-1));return list;}
    private boolean logged(){if(uid.length()>0&&prefs().getString("token","").length()>0)return true;loginDialog();return false;}
    private interface Task {Object run() throws Exception;}
    private interface Done {void run(Object value) throws Exception;}
    private void task(final Task job,final Done done){
        final int version=screenVersion;final ProgressDialog dialog=new ProgressDialog(widgetContext);dialog.setMessage(label(R.string.ui_004));dialog.setCancelable(false);dialog.show();
        worker.execute(new Runnable(){public void run(){
            Object result=null;Exception failure=null;
            try{Net.init(getAssets().open("roots.pem"));result=job.run();}catch(Exception e){failure=e;}
            final Object value=result;final Exception error=failure;
            handler.post(new Runnable(){public void run(){
                if(!destroyed)dialog.dismiss();if(destroyed||version!=screenVersion)return;
                if(error!=null){error(error);return;}try{done.run(value);}catch(Exception e){error(e);}
            }});
        }});
    }
    private void error(Exception e){if(destroyed)return;dialog().setTitle(label(R.string.ui_005)).setMessage(errorText(e)).setPositiveButton(label(R.string.ui_006),null).show();}
    private String errorText(Exception e){
        if(e instanceof UiFailure)return ((UiFailure)e).message(uiStrings);
        return label(R.string.generic_error);
    }
    private void toast(String t){Toast.makeText(this,t,Toast.LENGTH_LONG).show();}
    private void welcome(){
        screen="welcome";screenVersion++;if(covers!=null)covers.cancelPending();
        trackAdapter=null;trackList=null;moreLikes=null;moreSearch=null;moreWave=null;nowPlay=null;nowCover=null;nowStatus=null;seek=null;
        root=column();root.setBackgroundColor(PAPER);setContentView(root);
        LinearLayout bar=row();bar.setPadding(dp(10),0,dp(7),0);bar.setBackgroundDrawable(fill(0xff282828,0xff171717));
        ImageView logo = new ImageView(this);logo.setImageResource(R.drawable.logo);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);bar.addView(logo,new LinearLayout.LayoutParams(dp(46),-1));
        LinearLayout labels=column();labels.setGravity(Gravity.CENTER_VERTICAL);
        heading=text(label(R.string.ui_083),20,0xfff5f5f5);subheading=text(label(R.string.ui_084),12,0xffbdbdbd);
        labels.addView(heading);labels.addView(subheading);
        bar.addView(labels,new LinearLayout.LayoutParams(0,-1,1));
        root.addView(bar,new LinearLayout.LayoutParams(-1,dp(55)));
        body=column();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=scroll();
        TextView hero=text(label(R.string.ui_085),19,INK);bold(hero);hero.setPadding(dp(16),dp(18),dp(16),dp(6));list.addView(hero);
        TextView why=text(label(R.string.ui_086),14,MUTED);why.setPadding(dp(16),0,dp(16),dp(16));why.setLineSpacing(dp(3),1);list.addView(why);
        Button code=button(label(R.string.ui_087),new Runnable(){public void run(){deviceLogin();}});
        code.setTextSize(16);list.addView(code,new LinearLayout.LayoutParams(-1,dp(48)));
        Button manual=button(label(R.string.ui_088),new Runnable(){public void run(){tokenDialog();}});
        manual.setTextSize(16);list.addView(manual,new LinearLayout.LayoutParams(-1,dp(44)));
        Button later=button(label(R.string.ui_089),new Runnable(){public void run(){home();}});
        later.setTextSize(14);list.addView(later,new LinearLayout.LayoutParams(-1,dp(40)));
        appearanceItems(list,true);
        TextView foot=text(label(R.string.ui_090),12,MUTED);foot.setPadding(dp(16),dp(16),dp(16),dp(24));foot.setLineSpacing(dp(3),1);list.addView(foot);
    }
    private void home(){
        screen="home";shell(label(R.string.ui_007),label(R.string.ui_008),"home");LinearLayout list=scroll();
        item(list,"〰",label(R.string.wave_title),label(R.string.wave_detail),new Runnable(){public void run(){loadMyWave();}});
        item(list,"♥",label(R.string.ui_009),label(R.string.ui_010),new Runnable(){public void run(){loadLikes();}});
        item(list,"=",label(R.string.ui_011),label(R.string.ui_012),new Runnable(){public void run(){loadPlaylists();}});
        int count=0;try{count=Store.all(this).size();}catch(Exception ignored){}
        item(list,"↓",label(R.string.ui_013),label(R.string.ui_014,count),new Runnable(){public void run(){offline();}});
        item(list,"•",uid.length()==0?label(R.string.ui_017):login,uid.length()==0?label(R.string.ui_018):label(R.string.ui_019),new Runnable(){public void run(){settings();}});
        TextView foot=text(label(R.string.ui_020),12,MUTED);foot.setPadding(dp(18),dp(20),dp(18),dp(12));list.addView(foot);
    }
    private void loadMyWave(){
        if(!logged())return;
        final Api client=api();
        task(new Task(){public Object run()throws Exception{return client.myWave();}},new Done(){
            @SuppressWarnings("unchecked") public void run(Object value){
                ArrayList<Api.Track> tracks=(ArrayList<Api.Track>)value;
                showTracks(label(R.string.wave_title),tracks,false);
                if(subheading!=null)subheading.setText(label(R.string.wave_loaded));
            }
        });
    }
    private void loadMoreWave(){
        if(waveBusy||!"tracks".equals(screen)||!label(R.string.wave_title).equals(listTitle)||visible.isEmpty())return;
        if(moreWave!=null&&!moreWave.isEnabled())return;
        if(trackAdapter==null||trackList==null)return;
        waveBusy=true;
        if(moreWave!=null){moreWave.setEnabled(false);moreWave.setText(label(R.string.ui_004));}
        final int version=screenVersion;
        final String token=prefs().getString("token","");
        final String lastTrackId=visible.get(visible.size()-1).id;
        worker.execute(new Runnable(){public void run(){
            ArrayList<Api.Track> received=null;Exception failure=null;
            try{Net.init(getAssets().open("roots.pem"));received=new Api(token).myWave(lastTrackId);}catch(Exception e){failure=e;}
            final ArrayList<Api.Track> tracks=received;final Exception problem=failure;
            handler.post(new Runnable(){public void run(){
                if(destroyed||version!=screenVersion)return;
                waveBusy=false;
                if(problem!=null){updateWaveFooter();error(problem);return;}
                if(tracks==null||tracks.isEmpty()){if(moreWave!=null){moreWave.setText(label(R.string.wave_end));moreWave.setEnabled(false);}return;}
                HashSet<String> seen=new HashSet<String>();
                for(int i=0;i<visible.size();i++)seen.add(visible.get(i).id);
                int added=0;
                for(int i=0;i<tracks.size();i++){
                    Api.Track track=tracks.get(i);
                    if(track!=null&&track.id!=null&&!seen.contains(track.id)){visible.add(track);seen.add(track.id);added++;}
                }
                if(added==0){if(moreWave!=null){moreWave.setText(label(R.string.wave_no_new));moreWave.setEnabled(false);}return;}
                if(trackAdapter!=null)trackAdapter.notifyDataSetChanged();
                updateWaveFooter();
            }});
        }});
    }
    private void updateWaveFooter(){
        if(moreWave==null)return;
        moreWave.setEnabled(!waveBusy);
        moreWave.setText(waveBusy?label(R.string.ui_004):label(R.string.wave_more));
    }
    private void loadLikes(){loadLikes(null);}
    private void loadLikes(final Bundle saved){
        if(!logged())return;
        if(saved!=null){screen="likes";shell(label(R.string.ui_009),"","library");}
        final String user=uid;final Api client=api();
        task(new Task(){public Object run()throws Exception{
            LikesCache.State cached=LikesCache.read(MainActivity.this,user);
            if(cached!=null && (saved!=null||System.currentTimeMillis()-cached.savedAt<10*60*1000L))return cached;
            LikesCache.State state=new LikesCache.State();state.uid=user;
            try{state.ids=client.likedIds(user);int end=Math.min(20,state.ids.size());
                state.tracks.addAll(client.details(state.ids.subList(0,end)));state.next=end;
                LikesCache.write(MainActivity.this,state);return state;
            }catch(Exception e){if(cached!=null)return cached;throw e;}
        }},new Done(){public void run(Object v){
            likesState=(LikesCache.State)v;likesBusy=false;
            likedTrackIds.clear();likedTrackIds.addAll(likesState.ids);likedIdsLoaded=true;
            showTracks(label(R.string.ui_009),likesState.tracks,false);
            screen="likes";subheading.setText(label(R.string.ui_023,likesState.ids.size()));
            if(trackList==null)return;
            trackList.setOnScrollListener(new AbsListView.OnScrollListener(){
                public void onScroll(AbsListView list,int first,int count,int total){}
                public void onScrollStateChanged(AbsListView list,int state){
                    if(state==SCROLL_STATE_IDLE && list.getLastVisiblePosition()>=visible.size()-3)loadNextLikes();
                }
            });
            updateLikesFooter();restorePosition(saved);
        }});
    }
    private void updateLikesFooter(){
        if(moreLikes==null || likesState==null)return;
        moreLikes.setVisibility(likesState.next<likesState.ids.size()?View.VISIBLE:View.GONE);
        moreLikes.setEnabled(!likesBusy);
        moreLikes.setText(getString(likesBusy?R.string.ui_004:R.string.likes_more));
    }
    private void loadNextLikes(){
        if(!"likes".equals(screen)||likesBusy||likesState==null||likesState.next>=likesState.ids.size())return;
        final LikesCache.State state=likesState;final int version=screenVersion;
        final int end=Math.min(state.next+20,state.ids.size());final Api client=api();
        final ArrayList<String> ids=new ArrayList<String>(state.ids.subList(state.next,end));
        likesBusy=true;updateLikesFooter();
        worker.execute(new Runnable(){public void run(){
            ArrayList<Api.Track> found=null;Exception failure=null;
            try{found=client.details(ids);}catch(Exception e){failure=e;}
            final ArrayList<Api.Track> tracks=found;final Exception problem=failure;
            handler.post(new Runnable(){public void run(){
                if(destroyed||version!=screenVersion||state!=likesState)return;
                likesBusy=false;
                if(problem!=null){updateLikesFooter();toast(errorText(problem));return;}
                state.tracks.addAll(tracks);state.next=end;trackAdapter.notifyDataSetChanged();updateLikesFooter();
                final LikesCache.State copy=state.copy();
                worker.execute(new Runnable(){public void run(){try{LikesCache.write(MainActivity.this,copy);}catch(Exception ignored){}}});
            }});
        }});
    }
    private void loadPlaylists(){loadPlaylists(null);}
    private void loadPlaylists(final Bundle saved){
        if(!logged())return;
        if(saved!=null){screen="playlists";shell(label(R.string.ui_011),label(R.string.ui_021),"library");}
        task(new Task(){public Object run()throws Exception{
            JSONArray result=api().playlists(uid);Object saved=api().call("/users/"+Api.enc(uid)+"/likes/playlists",null);
            if(saved instanceof JSONArray){JSONArray a=(JSONArray)saved;for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);JSONObject p=j.optJSONObject("playlist");result.put(p==null?j:p);}}
            return result;
        }},new Done(){public void run(Object v)throws Exception{renderPlaylists((JSONArray)v);restorePosition(saved);}});
    }
    private void renderPlaylists(JSONArray a)throws JSONException{
            lastPlaylists=a;screen="playlists";shell(label(R.string.ui_011),label(R.string.ui_021),"library");renderedPlaylists=a;LinearLayout list=scroll();HashSet<String> seen=new HashSet<String>();
            for(int i=0;i<a.length();i++){
                final JSONObject p=a.getJSONObject(i);JSONObject owner=p.optJSONObject("owner");final String ownerId=owner==null?uid:owner.optString("uid",uid);final String kind=p.optString("kind","");
                if(kind.length()==0||seen.contains(ownerId+":"+kind))continue;seen.add(ownerId+":"+kind);
                item(list,"≡",p.optString("title",label(R.string.ui_022)),label(R.string.ui_023,p.optInt("trackCount",0)),new Runnable(){public void run(){
                    task(new Task(){public Object run()throws Exception{return api().playlist(ownerId,kind);}},new Done(){@SuppressWarnings("unchecked") public void run(Object v){showTracks(p.optString("title",label(R.string.ui_022)),(ArrayList<Api.Track>)v,false);playlistOwner=ownerId;playlistKind=kind;}});
                }});
            }
            if(seen.isEmpty()){TextView t=text(label(R.string.ui_024),16,MUTED);t.setPadding(dp(16),dp(20),0,0);list.addView(t);}
    }
    private void offline(){try{showTracks(label(R.string.ui_013),Store.all(this),true);}catch(Exception e){error(e);}}
    private void showTracks(String title,ArrayList<Api.Track> tracks,final boolean offline){
        final boolean searchResultsScreen=!offline&&title.equals(label(R.string.ui_049)+query);
        final boolean waveResultsScreen=!offline&&title.equals(label(R.string.wave_title));
        screen=offline?"offline":"tracks";visible=tracks;listTitle=title;shell(title,label(R.string.ui_023,tracks.size()),"library");
        if(tracks.isEmpty()){note(offline?label(R.string.ui_025):label(R.string.ui_026));return;}
        LinearLayout toolbar=row();toolbar.setPadding(dp(8),dp(3),dp(8),dp(3));
        toolbar.addView(button(label(R.string.ui_027),new Runnable(){public void run(){
            ArrayList<Api.Track> shuffled=new ArrayList<Api.Track>(visible);Collections.shuffle(shuffled);play(shuffled,0,waveResultsScreen,searchResultsScreen);
        }}),new LinearLayout.LayoutParams(0,dp(43),1));
        if(!offline)toolbar.addView(button(label(R.string.ui_028),new Runnable(){public void run(){confirmAll();}}),new LinearLayout.LayoutParams(dp(90),dp(43)));
        body.addView(toolbar);
        final ArrayList<Api.Track> items=tracks;
        trackList=new ListView(widgetContext);trackList.setCacheColorHint(PAPER);
        trackList.setDivider(new ColorDrawable(LINE));trackList.setDividerHeight(dp(1));
        if(searchResultsScreen){
            moreSearch=button(searchBusy?label(R.string.ui_004):label(R.string.search_more),new Runnable(){public void run(){loadMoreSearch();}});
            moreSearch.setVisibility(View.VISIBLE);trackList.addFooterView(moreSearch,null,false);
        }else if(waveResultsScreen){
            moreWave=button(waveBusy?label(R.string.ui_004):label(R.string.wave_more),new Runnable(){public void run(){loadMoreWave();}});
            moreWave.setVisibility(View.VISIBLE);trackList.addFooterView(moreWave,null,false);
        }else{
            moreLikes=button(label(R.string.likes_more),new Runnable(){public void run(){loadNextLikes();}});
            moreLikes.setVisibility(View.GONE);trackList.addFooterView(moreLikes,null,false);
        }
        trackAdapter=new TrackAdapter(items,offline);trackList.setAdapter(trackAdapter);
        trackList.setOnItemClickListener(new AdapterView.OnItemClickListener(){public void onItemClick(AdapterView<?> p,View v,int position,long id){if(position<items.size())play(items,position,waveResultsScreen,searchResultsScreen);}});
        trackList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener(){public boolean onItemLongClick(AdapterView<?> p,View v,int position,long id){if(position>=items.size())return false;trackMenu(items.get(position),offline);return true;}});
        body.addView(trackList,new LinearLayout.LayoutParams(-1,0,1));
        // Keep all remote track lists paged as the user reaches the end.
        if(searchResultsScreen){
            trackList.setOnScrollListener(new AbsListView.OnScrollListener(){
                public void onScroll(AbsListView list,int first,int count,int total){}
                public void onScrollStateChanged(AbsListView list,int state){
                    if(state==SCROLL_STATE_IDLE && list.getLastVisiblePosition()>=visible.size()-3)loadMoreSearch();
                }
            });
        }else if(waveResultsScreen){
            trackList.setOnScrollListener(new AbsListView.OnScrollListener(){
                public void onScroll(AbsListView list,int first,int count,int total){}
                public void onScrollStateChanged(AbsListView list,int state){
                    if(state==SCROLL_STATE_IDLE && list.getLastVisiblePosition()>=visible.size()-3)loadMoreWave();
                }
            });
        }
    }
    private static final class TrackRow {
        ImageView cover;TextView title,artist,more;Api.Track track;
    }
    private final class TrackAdapter extends BaseAdapter {
        private final ArrayList<Api.Track> items;private final boolean offline;
        TrackAdapter(ArrayList<Api.Track> tracks,boolean local){items=tracks;offline=local;}
        public int getCount(){return items.size();}
        public Object getItem(int p){return items.get(p);}
        public long getItemId(int p){return p;}
        public View getView(int position,View old,android.view.ViewGroup parent){
            final TrackRow holder;
            if(old==null){
                holder=new TrackRow();LinearLayout r=row();r.setPadding(dp(9),dp(7),dp(5),dp(7));r.setMinimumHeight(dp(66));
                holder.cover=new ImageView(MainActivity.this);holder.cover.setScaleType(ImageView.ScaleType.CENTER_CROP);holder.cover.setBackgroundColor(ART);
                r.addView(holder.cover,new LinearLayout.LayoutParams(dp(48),dp(48)));
                LinearLayout labels=column();labels.setPadding(dp(11),0,dp(4),0);
                holder.title=text("",16,INK);bold(holder.title);holder.title.setSingleLine(true);labels.addView(holder.title);
                holder.artist=text("",13,MUTED);holder.artist.setSingleLine(true);labels.addView(holder.artist);
                r.addView(labels,new LinearLayout.LayoutParams(0,-2,1));holder.more=text("...",25,MUTED);holder.more.setGravity(Gravity.CENTER);
                r.addView(holder.more,new LinearLayout.LayoutParams(dp(38),dp(48)));
                holder.more.setOnClickListener(new View.OnClickListener(){public void onClick(View v){trackMenu(holder.track,offline);}});
                r.setTag(holder);old=r;
            }else holder=(TrackRow)old.getTag();
            holder.track=items.get(position);holder.title.setText(holder.track.titleValue(uiStrings));holder.artist.setText(holder.track.artistValue(uiStrings));
            loadCover(holder.track,holder.cover,60);return old;
        }
    }
    private void play(ArrayList<Api.Track> tracks,int position){play(tracks,position,false,false);}
    private void play(ArrayList<Api.Track> tracks,int position,
                      boolean waveQueue,boolean searchQueue){
        if(service==null){toast(label(R.string.ui_029));return;}
        capturePlayerReturn();
        if(waveQueue){
            String cursor=visible.isEmpty()?tracks.get(tracks.size()-1).id:visible.get(visible.size()-1).id;
            service.playWave(tracks,position,cursor);
        }else if(searchQueue){
            service.playSearch(tracks,position,query,searchPage);
        }else service.play(tracks,position);
        player();
    }
    private void trackMenu(final Api.Track t,final boolean offline){
        String[] options=offline?new String[]{label(R.string.ui_030),label(R.string.ui_031)}:new String[]{label(R.string.ui_030),label(R.string.ui_032)};
        dialog().setTitle(t.titleValue(uiStrings)).setItems(options,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int which){
            if(which==0){ArrayList<Api.Track> a=new ArrayList<Api.Track>();a.add(t);play(a,0);}else if(offline){try{Store.delete(MainActivity.this,t);offline();}catch(Exception e){error(e);}}else download(t,true);
        }}).show();
    }
    private void confirmAll(){
        if("likes".equals(screen)&&likesState!=null&&likesState.next<likesState.ids.size()){toast(label(R.string.download_loaded_only));}
        final ArrayList<Api.Track> batch=new ArrayList<Api.Track>(visible);
        dialog().setTitle(label(R.string.ui_033,batch.size())).setMessage(label(R.string.ui_035))
            .setPositiveButton(label(R.string.ui_036),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){for(Api.Track t:batch)download(t,false);}}).setNegativeButton(label(R.string.ui_037),null).show();
    }
    private void download(final Api.Track t,final boolean announce){
        if(!logged())return;if(downloading.contains(t.id)){toast(label(R.string.ui_038));return;}
        downloading.add(t.id);final String token=prefs().getString("token","");if(announce)toast(label(R.string.ui_039)+t.titleValue(uiStrings));
        downloads.execute(new Runnable(){public void run(){
            Exception failure=null;File part=null;
            try{
                Net.init(getAssets().open("roots.pem"));File finalFile=Store.file(MainActivity.this,t);
                if(!finalFile.isFile()){
                    part=new File(finalFile.getAbsolutePath()+".part");Net.download(new Api(token).audio(t),part,new Net.Progress(){public void update(long n){}public boolean cancelled(){return destroyed;}});
                    if(!part.renameTo(finalFile))throw new UiFailure(R.string.ui_040);
                }
                Store.save(MainActivity.this,t);
            }catch(Exception e){failure=e;if(part!=null)part.delete();}
            final Exception error=failure;handler.post(new Runnable(){public void run(){downloading.remove(t.id);if(destroyed)return;if(error!=null){toast(t.titleValue(uiStrings)+": "+errorText(error));}else{toast(label(R.string.ui_041)+t.titleValue(uiStrings));}}});
        }});
    }
    private void loadCover(final Api.Track t,final ImageView image,final int size){
        covers.load(t,image,size);
    }
    private void capturePlayerReturn(){
        playerReturnScreen=screen;playerReturnTitle=listTitle;playerReturnTracks=visible;
        playerReturnOffline="offline".equals(screen);
        playerReturnOwner=playlistOwner;playerReturnKind=playlistKind;
        playerReturnSearchPage=searchPage;
        playerReturnDraft=searchField!=null?searchField.getText().toString():null;
        playerReturnPlaylists=lastPlaylists;
        playerReturnRow=0;playerReturnTop=0;
        if(trackList!=null){
            playerReturnRow=trackList.getFirstVisiblePosition();
            View first=trackList.getChildAt(0);if(first!=null)playerReturnTop=first.getTop();
        }
    }
    private void openPlayer(){capturePlayerReturn();player();}
    private void restorePlayerReturn(){
        String target=playerReturnScreen;
        if("tracks".equals(target)||"offline".equals(target)||"likes".equals(target)){
            ArrayList<Api.Track> tracks=playerReturnTracks!=null?playerReturnTracks:visible;
            if(tracks==null||playerReturnTitle==null||playerReturnTitle.length()==0){home();return;}
            showTracks(playerReturnTitle,tracks,playerReturnOffline);
            playlistOwner=playerReturnOwner==null?"":playerReturnOwner;
            playlistKind=playerReturnKind==null?"":playerReturnKind;
            searchPage=playerReturnSearchPage;
            if(playerReturnTitle.equals(label(R.string.wave_title))&&subheading!=null)subheading.setText(label(R.string.wave_loaded));
            if("likes".equals(target)){
                screen="likes";
                if(subheading!=null)subheading.setText(label(R.string.ui_023,likesState!=null?likesState.ids.size():visible.size()));
                if(trackList!=null)trackList.setOnScrollListener(new AbsListView.OnScrollListener(){
                    public void onScroll(AbsListView list,int first,int count,int total){}
                    public void onScrollStateChanged(AbsListView list,int state){
                        if(state==SCROLL_STATE_IDLE&&list.getLastVisiblePosition()>=visible.size()-3)loadNextLikes();
                    }
                });
                updateLikesFooter();
            }
            if(trackList!=null&&trackList.getCount()>0){
                int row=Math.max(0,Math.min(playerReturnRow,trackList.getCount()-1));
                trackList.setSelectionFromTop(row,playerReturnTop);
            }
            return;
        }
        if("search".equals(target)){
            search();
            if(playerReturnDraft!=null&&searchField!=null){
                searchField.setText(playerReturnDraft);
                searchField.setSelection(playerReturnDraft.length());
            }
            return;
        }
        if("settings".equals(target)){settings();return;}
        if("playlists".equals(target)){
            if(playerReturnPlaylists!=null)try{renderPlaylists(playerReturnPlaylists);return;}catch(JSONException ignored){}
            loadPlaylists();return;
        }
        home();
    }
    private void goBack(){
        if("player".equals(screen)){
            if(playerReturnScreen!=null&&playerReturnScreen.length()>0)restorePlayerReturn();else home();
            return;
        }
        if("tracks".equals(screen)){
            if(playlistKind!=null&&playlistKind.length()>0){
                if(lastPlaylists!=null)try{renderPlaylists(lastPlaylists);return;}catch(Exception ignored){}
                loadPlaylists();return;
            }
            if(query!=null&&query.length()>0&&listTitle!=null&&listTitle.equals(label(R.string.ui_049)+query)){search();return;}
            home();return;
        }
        home();
    }
    private void player(){
        final int scrollY=restorePlayerScroll>=0?restorePlayerScroll:("player".equals(screen)&&playerScroll!=null?playerScroll.getScrollY():0);
        screen="player";shell(label(R.string.ui_015),"","player");mini.setVisibility(View.GONE);
        Api.Track track=service==null?null:service.current();if(track==null){note(label(R.string.ui_042));return;}
        restorePlayerScroll=-1;
        final LinearLayout layout=column();layout.setBaselineAligned(false);
        final LinearLayout content=column();
        final ImageView cover=new ImageView(this);nowCover=cover;
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setBackgroundColor(ART);cover.setImageResource(android.R.drawable.ic_media_play);
        final LinearLayout.LayoutParams artParams=new LinearLayout.LayoutParams(dp(250),dp(250));
        final LinearLayout.LayoutParams infoParams=new LinearLayout.LayoutParams(-1,-2);
        layout.addView(cover,artParams);
        layout.addView(content,infoParams);
        playerOrientation=getResources().getConfiguration().orientation;
        if(getResources().getDisplayMetrics().widthPixels>getResources().getDisplayMetrics().heightPixels){
            int vw=getResources().getDisplayMetrics().widthPixels;
            int vh=getResources().getDisplayMetrics().heightPixels;
            int pad=Math.max(dp(24),(vw-dp(860))/2);
            int art=Math.min(Math.min(dp(320),(vw-2*pad-dp(24))*2/5),Math.max(dp(144),vh-dp(24)));
            layout.setOrientation(LinearLayout.HORIZONTAL);layout.setGravity(Gravity.CENTER_VERTICAL);
            layout.setPadding(pad,dp(12),pad,dp(12));
            artParams.width=art;artParams.height=art;artParams.gravity=Gravity.CENTER_VERTICAL;
            artParams.rightMargin=dp(24);artParams.bottomMargin=0;cover.setLayoutParams(artParams);
            infoParams.width=0;infoParams.weight=1;content.setLayoutParams(infoParams);
        }
        playerScroll=new ScrollView(widgetContext){
            private int restoreY=scrollY;
            private int lastWidth=-1,lastHeight=-1;
            private boolean lastWide;
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                final int width=View.MeasureSpec.getSize(widthSpec);
                final int height=View.MeasureSpec.getSize(heightSpec);
                // Wide = landscape viewport. Do not gate on dp(640) or SCREENLAYOUT_SIZE:
                // 7-inch tablets (e.g. MediaPad T3 7) and many phones report <640dp
                // landscape width / NORMAL size bucket, so those checks never fired.
                final boolean wide=width>height;
                if(width!=lastWidth||height!=lastHeight||wide!=lastWide){
                    lastWidth=width;lastHeight=height;lastWide=wide;
                    // Size the cover from the viewport, not the whole display.
                    int pad=wide?Math.max(dp(24),(width-dp(860))/2):dp(18);
                    int vertical=wide?dp(12):dp(18);
                    int gap=wide?dp(24):0;
                    int art=wide?Math.min(Math.min(dp(320),(width-2*pad-gap)*2/5),Math.max(dp(144),height-2*vertical))
                        :Math.max(1,Math.min(dp(250),width-2*pad));
                    layout.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
                    layout.setGravity(wide?Gravity.CENTER_VERTICAL:Gravity.TOP);
                    layout.setPadding(pad,vertical,pad,wide?vertical:dp(14));
                    artParams.width=art;artParams.height=art;
                    artParams.gravity=wide?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL;
                    artParams.rightMargin=gap;artParams.bottomMargin=wide?0:dp(18);
                    cover.setLayoutParams(artParams);
                    infoParams.width=wide?0:-1;infoParams.weight=wide?1:0;
                    content.setLayoutParams(infoParams);
                }
                super.onMeasure(widthSpec,heightSpec);
            }
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);
                if(restoreY>0){int y=restoreY;restoreY=0;scrollTo(0,y);}
            }
        };
        playerScroll.setFillViewport(true);
        playerScroll.addView(layout,new android.widget.FrameLayout.LayoutParams(-1,-2));
        body.addView(playerScroll,new LinearLayout.LayoutParams(-1,-1));
        loadCover(track,nowCover,Math.min(480,Math.max(320,dp(320))));
        TextView title=text(track.titleValue(uiStrings),22,INK);bold(title);content.addView(title);content.addView(text(track.artistValue(uiStrings),18,MUTED));
        likeTrackId=track.id;likeStateKnown=likedIdsLoaded;final String playerTrackId=track.id;
        nowLike=button(likeStateKnown?(likedTrackIds.contains(playerTrackId)?label(R.string.like_remove):label(R.string.like_add)):label(R.string.like_check),new Runnable(){public void run(){toggleCurrentLike();}});
        nowLike.setEnabled(likeStateKnown&&!likeBusy);LinearLayout.LayoutParams likeParams=new LinearLayout.LayoutParams(-1,dp(48));likeParams.topMargin=dp(8);likeParams.bottomMargin=dp(5);content.addView(nowLike,likeParams);
        if(!likedIdsLoaded)refreshLikedIds(playerTrackId,screenVersion,uid);
        nowStatus=text(service.statusText(uiStrings),12,MUTED);
        nowStatus.setPadding(0,dp(5),0,dp(4));
        nowStatus.setVisibility(
            service.hasPlaybackStatus()
            ? View.VISIBLE : View.GONE
        );
        content.addView(nowStatus);
        LinearLayout progress=row();elapsed=text("0:00",12,INK);total=text(time(track.duration),12,INK);seek=new SeekBar(widgetContext);seek.setMax(1000);
        GradientDrawable pg=fill(YELLOW,0xffffba00);pg.setCornerRadius(dp(3));GradientDrawable bg=fill(PROGRESS_DARK,PROGRESS_LIGHT);bg.setCornerRadius(dp(3));
        android.graphics.drawable.ClipDrawable clip=new android.graphics.drawable.ClipDrawable(pg,Gravity.LEFT,android.graphics.drawable.ClipDrawable.HORIZONTAL);
        LayerDrawable layer=new LayerDrawable(new Drawable[]{bg,clip}){
            @Override public void draw(Canvas canvas){
                int save=canvas.save();
                canvas.translate(0,-MainActivity.this.dp(5));
                try{super.draw(canvas);}finally{canvas.restoreToCount(save);}
            }
        };
        layer.setId(0,android.R.id.background);layer.setId(1,android.R.id.progress);seek.setProgressDrawable(layer);
        progress.addView(elapsed);progress.addView(seek,new LinearLayout.LayoutParams(0,dp(40),1));progress.addView(total);content.addView(progress);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){dragging=true;}public void onStopTrackingTouch(SeekBar b){dragging=false;if(service!=null)service.seek(service.duration()*b.getProgress()/1000);}public void onProgressChanged(SeekBar b,int value,boolean user){}});
        LinearLayout controls=row();
        prevButton=skipButton(PlaybackIcons.PREVIOUS);controls.addView(prevButton,new LinearLayout.LayoutParams(0,dp(62),1));
        nowPlay=playbackButton(30,ACCENT_INK,0,new Runnable(){public void run(){if(service!=null)service.toggle();}});
        nowPlay.setBackgroundDrawable(new ColorDrawable(YELLOW));
        setPlayIcon(nowPlay,service.isPlaying());controls.addView(nowPlay,new LinearLayout.LayoutParams(0,dp(62),1));
        nextButton=skipButton(PlaybackIcons.NEXT);controls.addView(nextButton,new LinearLayout.LayoutParams(0,dp(62),1));content.addView(controls);
        updatePlayer();
    }
    private void updateLikeButton(){
        if(nowLike==null||likeTrackId.length()==0)return;
        if(likeBusy&&likeTrackId.equals(likeBusyTrackId)){nowLike.setText(label(R.string.like_working));nowLike.setEnabled(false);return;}
        nowLike.setText(likedTrackIds.contains(likeTrackId)?label(R.string.like_remove):label(R.string.like_add));
        nowLike.setEnabled(likeStateKnown&&!likeBusy);
    }
    private void refreshLikedIds(final String targetTrack,final int version,final String targetUid){
        final String token=prefs().getString("token","");
        worker.execute(new Runnable(){public void run(){
            ArrayList<String> ids=null;Exception failure=null;
            try{Net.init(getAssets().open("roots.pem"));ids=new Api(token).likedIds(targetUid);}catch(Exception e){failure=e;}
            final ArrayList<String> loaded=ids;final Exception problem=failure;
            handler.post(new Runnable(){public void run(){
                if(destroyed||!targetUid.equals(uid))return;
                if(problem==null&&loaded!=null){likedTrackIds.clear();likedTrackIds.addAll(loaded);likedIdsLoaded=true;}
                if(version==screenVersion&&"player".equals(screen)&&targetTrack.equals(likeTrackId)){
                    likeStateKnown=true;updateLikeButton();
                }
            }});
        }});
    }
    private void toggleCurrentLike(){
        if(!logged()||!likeStateKnown||likeTrackId.length()==0||likeBusy)return;
        final String trackId=likeTrackId;final String targetUid=uid;final String token=prefs().getString("token","");
        final boolean add=!likedTrackIds.contains(trackId);
        likeBusy=true;likeBusyTrackId=trackId;updateLikeButton();
        worker.execute(new Runnable(){public void run(){
            Exception failure=null;
            try{Net.init(getAssets().open("roots.pem"));new Api(token).setTrackLiked(targetUid,trackId,add);}catch(Exception e){failure=e;}
            final Exception problem=failure;
            handler.post(new Runnable(){public void run(){
                if(destroyed)return;
                if(trackId.equals(likeBusyTrackId)){likeBusy=false;likeBusyTrackId="";}
                if(problem==null){
                    if(add)likedTrackIds.add(trackId);else likedTrackIds.remove(trackId);
                    LikesCache.invalidate(MainActivity.this,targetUid);
                    toast(getString(add?R.string.like_added:R.string.like_removed));
                }else toast(label(R.string.like_failed)+" "+(errorText(problem)));
                if("player".equals(screen)&&nowLike!=null){if(trackId.equals(likeTrackId))likeStateKnown=true;updateLikeButton();}
            }});
        }});
    }
    private static String time(int ms){int s=ms/1000;return (s/60)+":"+(s%60<10?"0":"")+(s%60);}
    private void updatePlayer(){
        if(mini==null)return;Api.Track current=service==null?null:service.current();mini.setVisibility(current==null||"player".equals(screen)?View.GONE:View.VISIBLE);
        if(current==null)return;miniTitle.setText(current.titleValue(uiStrings));miniDetail.setText(current.artistValue(uiStrings));
        miniDetail.setVisibility(View.VISIBLE);setPlayIcon(miniPlay,service.isPlaying());
        if("player".equals(screen)&&nowStatus!=null){
            if(nowCover!=null&&!String.valueOf(nowCover.getTag()).startsWith(current.id+":")){player();return;}
            boolean showStatus=service.hasPlaybackStatus();
            nowStatus.setText(showStatus?service.statusText(uiStrings):"");
            nowStatus.setVisibility(showStatus?View.VISIBLE:View.GONE);
            setPlayIcon(nowPlay,service.isPlaying());int duration=service.duration();elapsed.setText(time(service.position()));total.setText(time(duration>0?duration:current.duration));if(!dragging)seek.setProgress(duration>0?(int)(1000L*service.position()/duration):0);
        }
    }
    private void search(){
        screen="search";shell(label(R.string.ui_044),label(R.string.ui_045),"search");LinearLayout controls=row();controls.setPadding(dp(8),dp(8),dp(8),0);
        final EditText field=new EditText(widgetContext);searchField=field;field.setTextSize(16);field.setSingleLine(true);field.setHint(label(R.string.ui_046));field.setText(query);controls.addView(field,new LinearLayout.LayoutParams(0,dp(48),1));
        controls.addView(button(label(R.string.ui_047),new Runnable(){public void run(){query=field.getText().toString().trim();searchPage=0;runSearch();}}));body.addView(controls);note(label(R.string.ui_048));
    }
    private void runSearch(){
        if(!logged())return;if(query.length()==0)return;
        searchPage=0;searchBusy=false;
        final String requestedQuery=query;
        task(new Task(){public Object run()throws Exception{return api().search(requestedQuery,0);}},new Done(){@SuppressWarnings("unchecked")public void run(Object v){showTracks(label(R.string.ui_049)+requestedQuery,(ArrayList<Api.Track>)v,false);}});
    }
    @SuppressWarnings("unchecked")
    private void loadMoreSearch(){
        if(searchBusy||query.length()==0||!"tracks".equals(screen)
            ||!listTitle.equals(label(R.string.ui_049)+query)
            ||trackAdapter==null||trackList==null)return;
        if(moreSearch!=null&&!moreSearch.isEnabled())return;
        searchBusy=true;
        if(moreSearch!=null){moreSearch.setEnabled(false);moreSearch.setText(label(R.string.ui_004));}
        final int requestedPage=searchPage+1;
        final String requestedQuery=query;
        final int version=screenVersion;
        final String token=prefs().getString("token","");
        worker.execute(new Runnable(){public void run(){
            ArrayList<Api.Track> received=null;Exception failure=null;
            try{Net.init(getAssets().open("roots.pem"));received=new Api(token).search(requestedQuery,requestedPage);}catch(Exception e){failure=e;}
            final ArrayList<Api.Track> extra=received;final Exception problem=failure;
            handler.post(new Runnable(){public void run(){
                if(destroyed)return;
                if(version!=screenVersion){searchBusy=false;return;}
                searchBusy=false;
                if(!requestedQuery.equals(query)||!"tracks".equals(screen))return;
                if(problem!=null){updateSearchFooter();error(problem);return;}
                if(extra==null||extra.isEmpty()){
                    if(moreSearch!=null){moreSearch.setText(label(R.string.search_end));moreSearch.setEnabled(false);}
                    return;
                }
                HashSet<String> seen=new HashSet<String>();
                for(int i=0;i<visible.size();i++)if(visible.get(i)!=null)seen.add(visible.get(i).id);
                int added=0;
                for(int i=0;i<extra.size();i++){
                    Api.Track track=extra.get(i);
                    if(track!=null&&track.id!=null&&!seen.contains(track.id)){visible.add(track);seen.add(track.id);added++;}
                }
                searchPage=requestedPage;
                if(added==0){if(moreSearch!=null){moreSearch.setText(label(R.string.search_end));moreSearch.setEnabled(false);}return;}
                if(trackAdapter!=null)trackAdapter.notifyDataSetChanged();
                if(subheading!=null)subheading.setText(label(R.string.ui_023,visible.size()));
                updateSearchFooter();
            }});
        }});
    }
    private void updateSearchFooter(){
        if(moreSearch==null)return;
        moreSearch.setEnabled(!searchBusy);
        moreSearch.setText(searchBusy?label(R.string.ui_004):label(R.string.search_more));
    }
    private void settings(){
        screen="settings";shell(label(R.string.ui_003),label(R.string.ui_050),"settings");LinearLayout list=scroll();
        item(list,"•",uid.length()>0?login:label(R.string.ui_017),label(R.string.ui_051),new Runnable(){public void run(){loginDialog();}});
        item(list,"↻",label(R.string.ui_052),label(R.string.ui_053),new Runnable(){public void run(){
            task(new Task(){public Object run()throws Exception{Net.Response r=Net.open(Api.BASE+"/account/status",null,null);try{if(r.code!=200&&r.code!=401&&r.code!=403)throw new IOException("HTTP "+r.code);return label(R.string.ui_054)+r.code;}finally{r.close();}}},new Done(){public void run(Object v){dialog().setTitle(label(R.string.ui_055)).setMessage((String)v).setPositiveButton(label(R.string.ui_056),null).show();}});
        }});
        if(uid.length()>0)item(list,"×",label(R.string.ui_058),label(R.string.ui_059),new Runnable(){public void run(){prefs().edit().clear().commit();uid="";login="";likedTrackIds.clear();likedIdsLoaded=false;likesState=null;if(service!=null)service.stop();welcome();}});
        appearanceItems(list,false);
        TextView info=text(label(R.string.ui_060),13,MUTED);info.setPadding(dp(16),dp(16),dp(16),dp(20));list.addView(info);
    }
    private void loginDialog(){
        dialog().setTitle(label(R.string.ui_061))
            .setItems(new String[]{label(R.string.ui_062), label(R.string.ui_063)},new DialogInterface.OnClickListener(){
                public void onClick(DialogInterface d,int which){if(which==0)deviceLogin();else tokenDialog();}
            }).setNegativeButton(label(R.string.ui_037),null).show();
    }
    private void saveAccount(String token,JSONObject status)throws Exception{
        JSONObject account=status.getJSONObject("account");String user=account.optString("uid","");
        if(user.length()==0)throw new UiFailure(R.string.ui_064);
        uid=user;login=account.optString("displayName",account.optString("login",label(R.string.ui_065)));
        likedTrackIds.clear();likedIdsLoaded=false;likesState=null;
        prefs().edit().putString("token",token).putString("uid",uid).putString("login",login).commit();
        home();toast(label(R.string.ui_066));
    }
    private void deviceLogin(){
        task(new Task(){public Object run()throws Exception{return DeviceAuth.request();}},new Done(){
            public void run(Object value)throws Exception{showDeviceCode((JSONObject)value);}
        });
    }
    private void showDeviceCode(final JSONObject code)throws Exception{
        final int ticket=++authSession;
        final String url=DeviceAuth.verificationUrl(code);
        final String deviceCode=code.getString("device_code");
        final long deadline=SystemClock.elapsedRealtime()+Math.max(30,code.optInt("expires_in",300))*1000L;
        final int[] interval={Math.max(5,code.optInt("interval",5))*1000};
        LinearLayout box=column();box.setPadding(dp(18),dp(10),dp(18),dp(10));
        box.addView(text(label(R.string.ui_067),15,INK));
        TextView link=text(url,17,INK);link.setPadding(0,dp(8),0,dp(8));box.addView(link);
        TextView digits=text(code.getString("user_code"),30,INK);bold(digits);digits.setGravity(Gravity.CENTER);box.addView(digits);
        final TextView status=text(label(R.string.ui_068),14,MUTED);status.setPadding(0,dp(12),0,0);box.addView(status);
        deviceDialog=dialog().setTitle(label(R.string.ui_069)).setView(box)
            .setNegativeButton(label(R.string.ui_037),null).setNeutralButton(label(R.string.ui_070),null).create();
        deviceDialog.setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface d){if(ticket==authSession)authSession++;}});
        deviceDialog.show();deviceDialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener(){public void onClick(View v){
            try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}catch(Exception e){toast(label(R.string.ui_071));}
        }});
        final Runnable poll=new Runnable(){public void run(){
            if(destroyed||ticket!=authSession)return;
            if(SystemClock.elapsedRealtime()>=deadline){status.setText(label(R.string.ui_072));return;}
            worker.execute(new Runnable(){public void run(){
                JSONObject response=null,account=null;String token=null;Exception failure=null;
                try{Net.init(getAssets().open("roots.pem"));response=DeviceAuth.poll(deviceCode);
                    token=response.optString("access_token","");if(token.length()>0)account=new Api(token).status();
                }catch(Exception e){failure=e;}
                final JSONObject result=response,profile=account;final String access=token;final Exception error=failure;
                handler.post(new Runnable(){public void run(){
                    if(destroyed||ticket!=authSession)return;
                    if(error!=null){status.setText(label(R.string.ui_073));schedule();return;}
                    if(profile!=null){try{deviceDialog.dismiss();saveAccount(access,profile);}catch(Exception e){error(e);}return;}
                    String kind=result.optString("error","");
                    if("authorization_pending".equals(kind)){status.setText(label(R.string.ui_074));schedule();}
                    else if("slow_down".equals(kind)){interval[0]+=5000;schedule();}
                    else{status.setText(label(R.string.ui_075)+kind+label(R.string.ui_076));}
                }
                private void schedule(){handler.postDelayed(new Runnable(){public void run(){pollAgain(ticket);}},interval[0]);}
                });
            }});
        }};
        authPoll=poll;handler.postDelayed(poll,interval[0]);
    }
    private Runnable authPoll;
    private void pollAgain(int ticket){if(!destroyed&&ticket==authSession&&authPoll!=null)authPoll.run();}
    private void tokenDialog(){
        LinearLayout box=column();box.setPadding(dp(16),dp(8),dp(16),0);TextView instruction=text(label(R.string.ui_077),14,INK);box.addView(instruction);
        final EditText token=new EditText(widgetContext);token.setSingleLine(true);token.setHint(label(R.string.ui_078));token.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);box.addView(token);
        dialog().setTitle(label(R.string.ui_079)).setView(box).setNegativeButton(label(R.string.ui_037),null).setPositiveButton(label(R.string.ui_080),new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int which){
            final String value=token.getText().toString().trim();if(value.length()<10||!value.matches("[A-Za-z0-9_\\-.]+")){toast(label(R.string.ui_081));return;}
            task(new Task(){public Object run()throws Exception{return new Api(value).status();}},new Done(){public void run(Object v)throws Exception{
                saveAccount(value,(JSONObject)v);
            }});
        }}).show();
    }
    public void onBackPressed(){if(!"home".equals(screen))goBack();else super.onBackPressed();}
    public void onLowMemory(){super.onLowMemory();if(covers!=null)covers.trim();}
    public void onDestroy(){destroyed=true;authSession++;if(deviceDialog!=null)deviceDialog.dismiss();handler.removeCallbacksAndMessages(null);if(bound){if(service!=null)service.changed=null;unbindService(connection);}worker.shutdownNow();downloads.shutdownNow();if(covers!=null)covers.close();super.onDestroy();}
}
