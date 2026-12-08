package br.com.bingo.chamada;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.os.PowerManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

public class ZipService extends AccessibilityService {
    static ZipService instance;
    private static final long WATCHDOG_MS = 120;
    private static final long RETRY_MS = 700;
    private static final long DOT_SETTLE_MS = 4000;
    final Handler handler = new Handler(Looper.getMainLooper());
    boolean running;
    boolean wantsCall;
    boolean composerConfirmed;
    long lastClick;
    long startedAt;
    long composerSeenAt;
    int composerWindow = -1;
    String lastAction = "";
    String targetName = DotSettings.DEFAULT_NAME;
    final Runnable tick = () -> step();

    @Override protected void onServiceConnected() {
        instance = this;

    }
    @Override public void onDestroy() { instance = null; handler.removeCallbacks(tick); super.onDestroy(); }
    @Override public void onInterrupt() {
        // Android interrupts Accessibility feedback, which this service does not produce.
        // Opening a media app must not cancel the explicitly armed navigation request.
        android.util.Log.d("TalkToDot", "Feedback interrupted; navigation remains armed");
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (running) schedule(0);
    }
    void arm(boolean call,long started) {
        targetName=DotSettings.name(this);
        wantsCall=call;
        composerConfirmed=false;
        startedAt=started;
        running=true; lastClick=0; lastAction=""; composerSeenAt=0; composerWindow=-1;
        android.util.Log.d("TalkToDot", "Navigation armed");
        schedule(0);
    }
    void schedule(long delay) {
        handler.removeCallbacks(tick);
        handler.postDelayed(tick,delay);
    }
    void stop() {
        running=false; handler.removeCallbacks(tick);
        wantsCall=false;
    }
    void step() {
        if (!running) return;
        if (!getSystemService(PowerManager.class).isInteractive() || getSystemService(KeyguardManager.class).isKeyguardLocked()) { stop(); return; }
        if (!CallPolicy.validRequest(startedAt,SystemClock.elapsedRealtime())) {
            android.util.Log.d("TalkToDot", "Navigation deadline expired");
            Toast.makeText(this,composerConfirmed
                    ? "Abri a conversa, mas não identifiquei o botão de chamada. Use o telefone no topo."
                    : "Não consegui confirmar a conversa do Dot. Abra pelo ChatGPT.",Toast.LENGTH_LONG).show();
            stop(); return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName()!=null && "com.openai.chatgpt".contentEquals(root.getPackageName()) && root.refresh()) {
            boolean sidebar = find(root,"Scheduled",true)!=null || find(root,"Agendadas",true)!=null || find(root,"Agendado",true)!=null;
            if (!sidebar && hasComposer(root)) {
                long now=SystemClock.elapsedRealtime();
                if (composerWindow!=root.getWindowId() || composerSeenAt==0) {
                    composerWindow=root.getWindowId(); composerSeenAt=now;
                }
                // Confirm the destination survived a screen update instead of accepting a stale tree.
                if (now-composerSeenAt>=150) {
                    android.util.Log.d("TalkToDot", "Navigation completed in " + (now-startedAt) + " ms");
                    if (!wantsCall) { stop(); return; }
                    composerConfirmed=true;
                    AccessibilityNodeInfo call=uniqueCall(root);
                    if (call==null) { schedule(WATCHDOG_MS); return; }
                    stop();
                    AccessibilityNodeInfo current=getRootInActiveWindow();
                    AccessibilityNodeInfo button=current!=null && current.getWindowId()==root.getWindowId()
                            && isCurrentChatGptWindow(current) && current.refresh() && hasComposer(current)
                            ? uniqueCall(current) : null;
                    if (button==null || !button.equals(call) || !button.refresh()
                            || !isCurrentChatGptWindow(button)
                            || getSystemService(KeyguardManager.class).isKeyguardLocked()
                            || !button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        Toast.makeText(this,"A chamada não foi iniciada. Use o botão do telefone no ChatGPT.",Toast.LENGTH_LONG).show();
                    }
                    return;
                }
                schedule(150-(now-composerSeenAt)); return;
            }
            composerSeenAt=0; composerWindow=-1;
            // The old chat controls can remain visible while the selected Dot loads.
            // Do not reopen the menu during that transition; recover if it stalls.
            if (!sidebar && "dot".equals(lastAction)
                    && SystemClock.elapsedRealtime()-lastClick<DOT_SETTLE_MS) {
                schedule(WATCHDOG_MS); return;
            }
            AccessibilityNodeInfo target;
            String action;
            if (sidebar) { target=find(root,targetName,true); action="dot"; }
            else {
                target=find(root,"Menu",true); action="menu";
                if (target==null) {
                    action="up";
                    target=find(root,"Navegar para cima",true);
                    if (target==null) target=find(root,"Navigate up",true);
                }
            }
            long sinceClick=SystemClock.elapsedRealtime()-lastClick;
            // Advance immediately when the next screen exposes a different action.
            // Retry an unchanged screen slowly to avoid toggling its menu twice.
            if (target!=null && (!action.equals(lastAction) || sinceClick>=RETRY_MS)) {
                if (click(target)) { lastAction=action; android.util.Log.d("TalkToDot", "Navigation action: " + action); }
            }
        }
        schedule(WATCHDOG_MS);
    }
    AccessibilityNodeInfo find(AccessibilityNodeInfo n, String wanted, boolean exact) {
        if (n==null) return null;
        CharSequence[] labels={n.getText(),n.getContentDescription(),n.getHintText()};
        if (n.isVisibleToUser()) for (CharSequence s:labels) if (s!=null && (exact ? wanted.equals(s.toString()) : s.toString().contains(wanted))) return n;
        for (int i=0;i<n.getChildCount();i++) { AccessibilityNodeInfo found=find(n.getChild(i),wanted,exact); if(found!=null)return found; }
        return null;
    }
    boolean isCurrentChatGptWindow(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo current=getRootInActiveWindow();
        return current!=null && current.getWindowId()==n.getWindowId()
                && current.getPackageName()!=null
                && "com.openai.chatgpt".contentEquals(current.getPackageName());
    }
    boolean click(AccessibilityNodeInfo n) {
        if (!isCurrentChatGptWindow(n) || !n.refresh() || !n.isVisibleToUser()) return false;
        AccessibilityNodeInfo parent=n;
        for(int i=0;i<6 && parent!=null;i++,parent=parent.getParent())
            if(parent.isClickable() && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                lastClick=SystemClock.elapsedRealtime();
                return true;
            }
        return false;
    }

    private boolean hasComposer(AccessibilityNodeInfo n) {
        if(n==null) return false;
        if(n.isVisibleToUser() && n.isEditable() && (CallPolicy.matchesComposer(label(n.getHintText()),targetName)
                || CallPolicy.matchesComposer(label(n.getContentDescription()),targetName)
                || CallPolicy.matchesComposer(label(n.getText()),targetName))) return true;
        for(int i=0;i<n.getChildCount();i++) if(hasComposer(n.getChild(i))) return true;
        return false;
    }

    private AccessibilityNodeInfo uniqueCall(AccessibilityNodeInfo n) {
        java.util.ArrayList<AccessibilityNodeInfo> matches=new java.util.ArrayList<>(2);
        collectCalls(n,matches);
        return matches.size()==1 ? matches.get(0) : null;
    }

    private void collectCalls(AccessibilityNodeInfo n,java.util.List<AccessibilityNodeInfo> matches) {
        if(n==null || matches.size()>1) return;
        if(n.isVisibleToUser() && n.isEnabled() && n.isClickable() && !n.isEditable()
                && "android.widget.Button".contentEquals(label(n.getClassName()))
                && "com.openai.chatgpt".contentEquals(label(n.getPackageName()))
                && (CallPolicy.matchesCall(label(n.getContentDescription()),targetName)
                    || CallPolicy.matchesCall(label(n.getText()),targetName))) matches.add(n);
        for(int i=0;i<n.getChildCount();i++) collectCalls(n.getChild(i),matches);
    }

    private static String label(CharSequence s) { return s==null ? "" : s.toString(); }
}
