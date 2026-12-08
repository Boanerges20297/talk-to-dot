package br.com.bingo.chamada;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.graphics.Rect;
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
    boolean diagnosticCaptured;
    String report="";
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
        diagnosticCaptured=false;
        report="";
        saveReport("solicitado; aguardando janela do ChatGPT");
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
            saveReport(report+" | expirou sem executar ação de chamada");
            android.util.Log.d("TalkToDot", "Navigation deadline expired");
            Toast.makeText(this,composerConfirmed
                    ? "Abri a conversa, mas não identifiquei o botão de chamada. Use o telefone no topo."
                    : "Não consegui confirmar a conversa do Dot. Abra pelo ChatGPT.",Toast.LENGTH_LONG).show();
            stop(); return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName()!=null && "com.openai.chatgpt".contentEquals(root.getPackageName()) && root.refresh()) {
            boolean sidebar = find(root,"Scheduled",true)!=null || find(root,"Agendadas",true)!=null || find(root,"Agendado",true)!=null || find(root,"Agendamentos",true)!=null || find(root,"Tarefas agendadas",true)!=null;
            boolean editableComposer=hasComposer(root);
            if(wantsCall && (!diagnosticCaptured || onDiagnosticFrame())) diagnose(root,editableComposer);
            if (!sidebar && (editableComposer || hasDotIdentity(root))) {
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
                            && isCurrentChatGptWindow(current) && current.refresh() && hasDotIdentity(current)
                            ? uniqueCall(current) : null;
                    boolean actuated=!(button==null || !button.refresh()
                            || !isCurrentChatGptWindow(button)
                            || getSystemService(KeyguardManager.class).isKeyguardLocked()
                            || !button.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                    saveReport(report+(actuated ? " | Android aceitou o clique" : " | clique não executado"));
                    if(!actuated) {
                        Toast.makeText(this,"A chamada não foi iniciada. Use o botão do telefone no ChatGPT.",Toast.LENGTH_LONG).show();
                    }
                    return;
                }
                schedule(150-(now-composerSeenAt)); return;
            }
            composerSeenAt=0; composerWindow=-1;
            // The old chat controls can remain visible while the selected Dot loads.
            // Do not reopen the menu during that transition; recover if it stalls.
            if (!sidebar && ("dot".equals(lastAction) || "dot-tab".equals(lastAction))
                    && SystemClock.elapsedRealtime()-lastClick<DOT_SETTLE_MS) {
                schedule(WATCHDOG_MS); return;
            }
            AccessibilityNodeInfo target;
            String action;
            if (sidebar) { target=find(root,targetName,true); action="dot"; }
            else {
                target="dot-tab".equals(lastAction) ? null : findDotTab(root); action="dot-tab";
                if(target==null) {
                    action="menu";
                    for(String name:new String[]{"Menu","Abrir menu","Open menu","Abrir barra lateral","Open sidebar","Barra lateral"}) {
                        target=find(root,name,true);
                        if(target!=null) break;
                    }
                }
                if(target==null) {
                    action="up";
                    target=find(root,"Navegar para cima",true);
                    if(target==null) target=find(root,"Navigate up",true);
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

    private long lastDiagnosticAt;
    private boolean onDiagnosticFrame() {
        return SystemClock.elapsedRealtime()-lastDiagnosticAt>=350;
    }

    private void saveReport(String value) {
        if(value.equals(report)) return;
        report=value;
        getSharedPreferences("shortcut",0).edit().putString("report","Bingo 0.1.5 | "+value).apply();
    }

    private void diagnose(AccessibilityNodeInfo root,boolean editable) {
        lastDiagnosticAt=SystemClock.elapsedRealtime();
        diagnosticCaptured=true;
        Rect screen=new Rect();
        root.getBoundsInScreen(screen);
        Diagnostic data=new Diagnostic();
        inspect(root,screen,data,0);
        saveReport("ChatGPT aberto | identidade="+CallPolicy.confirmsDot(editable,data.composer,data.title)
                +" | editor="+(editable ? "confirmado" : "não confirmado")
                +" | rótulo do editor="+data.composer+" | título="+data.title
                +" | topo direito="+data.nodes+" | clicáveis="+data.clicks
                +" | rótulos de chamada="+data.callNames+" | botão elegível="+(uniqueCall(root)!=null));
    }

    private static final class Diagnostic {
        boolean composer,title;
        int nodes,clicks,callNames,seen;
    }

    private void inspect(AccessibilityNodeInfo node,Rect screen,Diagnostic data,int depth) {
        if(node==null || depth>55 || ++data.seen>1400) return;
        if(node.isVisibleToUser()) {
            Rect bounds=new Rect();
            node.getBoundsInScreen(bounds);
            if(!bounds.isEmpty()) {
                int x=bounds.centerX(), y=bounds.centerY();
                // Only booleans and counts leave the traversal; never keep text or screenshots.
                if(y>=screen.top+screen.height()/2) {
                    data.composer |= CallPolicy.matchesComposer(label(node.getHintText()),targetName)
                            || CallPolicy.matchesComposer(label(node.getContentDescription()),targetName)
                            || CallPolicy.matchesComposer(label(node.getText()),targetName);
                }
                if(y>=screen.top && y<screen.top+screen.height()/5
                        && Math.abs(x-screen.centerX())<screen.width()/5) {
                    data.title |= targetName.equals(label(node.getText())) || targetName.equals(label(node.getContentDescription()));
                }
                if(CallPolicy.inHeaderSlot(x,y,screen.left,screen.top,screen.width(),screen.height(),true)
                        && bounds.width()<=screen.width()/4 && bounds.height()<=screen.height()/7) {
                    data.nodes++;
                    if(actionable(node)) data.clicks++;
                    if(CallPolicy.matchesCall(label(node.getText()),targetName)
                            || CallPolicy.matchesCall(label(node.getContentDescription()),targetName)) data.callNames++;
                }
            }
        }
        for(int j=0;j<node.getChildCount();j++) inspect(node.getChild(j),screen,data,depth+1);
    }

    private AccessibilityNodeInfo findDotTab(AccessibilityNodeInfo root) {
        Rect bounds=new Rect();
        root.getBoundsInScreen(bounds);
        java.util.LinkedHashSet<AccessibilityNodeInfo> matches=new java.util.LinkedHashSet<>();
        collectDotTab(root,bounds,matches);
        return matches.size()==1 ? matches.iterator().next() : null;
    }

    private void collectDotTab(AccessibilityNodeInfo node,Rect screen,java.util.Set<AccessibilityNodeInfo> matches) {
        if(node==null || matches.size()>1) return;
        Rect area=new Rect();
        node.getBoundsInScreen(area);
        if(node.isVisibleToUser() && !area.isEmpty()
                && CallPolicy.inDotTabSlot(area.centerX(),area.centerY(),screen.left,screen.top,screen.width(),screen.height())
                && (CallPolicy.isDotTab(label(node.getText())) || CallPolicy.isDotTab(label(node.getContentDescription())))) {
            AccessibilityNodeInfo p=node;
            for(int i=0;i<3 && p!=null;i++,p=p.getParent()) {
                Rect hit=new Rect();
                p.getBoundsInScreen(hit);
                if(hit.isEmpty() || hit.width()>screen.width()/3 || hit.height()>screen.height()/6
                        || !CallPolicy.inDotTabSlot(hit.centerX(),hit.centerY(),screen.left,screen.top,screen.width(),screen.height())) break;
                if(actionable(p) && !p.isSelected()) { matches.add(p); break; }
            }
        }
        for(int i=0;i<node.getChildCount();i++) collectDotTab(node.getChild(i),screen,matches);
    }

    private boolean hasComposer(AccessibilityNodeInfo n) {
        if(n==null) return false;
        if(n.isVisibleToUser() && n.isEditable() && (CallPolicy.matchesComposer(label(n.getHintText()),targetName)
                || CallPolicy.matchesComposer(label(n.getContentDescription()),targetName)
                || CallPolicy.matchesComposer(label(n.getText()),targetName))) return true;
        for(int i=0;i<n.getChildCount();i++) if(hasComposer(n.getChild(i))) return true;
        return false;
    }

    private boolean hasDotIdentity(AccessibilityNodeInfo root) {
        if(hasComposer(root)) return true;
        Rect screen=new Rect();
        root.getBoundsInScreen(screen);
        Diagnostic data=new Diagnostic();
        inspect(root,screen,data,0);
        return CallPolicy.confirmsDot(false,data.composer,data.title);
    }

    private AccessibilityNodeInfo uniqueCall(AccessibilityNodeInfo root) {
        Rect screen=new Rect();
        root.getBoundsInScreen(screen);
        if(screen.isEmpty()) return null;
        java.util.LinkedHashSet<AccessibilityNodeInfo> named=new java.util.LinkedHashSet<>();
        java.util.LinkedHashSet<AccessibilityNodeInfo> controls=new java.util.LinkedHashSet<>();
        java.util.LinkedHashSet<AccessibilityNodeInfo> clickable=new java.util.LinkedHashSet<>();
        java.util.LinkedHashSet<AccessibilityNodeInfo> labels=new java.util.LinkedHashSet<>();
        boolean[] anchors=new boolean[2];
        inspectHeader(root,screen,named,controls,clickable,labels,anchors);
        if(named.size()==1) return named.iterator().next();
        if(!named.isEmpty()) return null;
        // The Compose label can be a sibling of the clickable button rather than its child.
        if(labels.size()==1 && clickable.size()==1) {
            AccessibilityNodeInfo control=clickable.iterator().next();
            Rect a=new Rect(), b=new Rect();
            labels.iterator().next().getBoundsInScreen(a);
            control.getBoundsInScreen(b);
            boolean aligned=Rect.intersects(a,b)
                    || (Math.abs(a.centerX()-b.centerX())<=screen.width()/12
                        && Math.abs(a.centerY()-b.centerY())<=screen.height()/25);
            if(CallPolicy.uniqueHeaderPair(labels.size(),clickable.size(),aligned)) return control;
            return null;
        }
        if(!labels.isEmpty()) return null;
        // Unlabelled handset: require both independent header anchors and exactly one
        // actionable node in the handset slot. Never synthesize a coordinate tap.
        return anchors[0] && anchors[1] && controls.size()==1 ? controls.iterator().next() : null;
    }

    private void inspectHeader(AccessibilityNodeInfo n,Rect screen,
            java.util.Set<AccessibilityNodeInfo> named,java.util.Set<AccessibilityNodeInfo> controls,
            java.util.Set<AccessibilityNodeInfo> clickable,java.util.Set<AccessibilityNodeInfo> labels,
            boolean[] anchors) {
        if(n==null) return;
        Rect area=new Rect();
        n.getBoundsInScreen(area);
        if(n.isVisibleToUser() && !area.isEmpty() && "com.openai.chatgpt".equals(label(n.getPackageName()))) {
            int x=area.centerX(), y=area.centerY();
            String t=label(n.getText()), d=label(n.getContentDescription());
            boolean right=CallPolicy.inHeaderSlot(x,y,screen.left,screen.top,screen.width(),screen.height(),true);
            boolean left=CallPolicy.inHeaderSlot(x,y,screen.left,screen.top,screen.width(),screen.height(),false);
            boolean inHeader=y>=screen.top && y<screen.top+screen.height()/5;
            boolean inCenter=inHeader && Math.abs(x-screen.centerX())<screen.width()/5;
            if(inCenter && (targetName.equals(t) || targetName.equals(d))) anchors[0]=true;
            if(left && (isMenu(t) || isMenu(d))) anchors[1]=true;
            if(right && area.width()<=screen.width()/4 && area.height()<=screen.height()/7) {
                if(actionable(n)) {
                    clickable.add(n);
                    if(!n.isLongClickable() && t.isEmpty() && d.isEmpty()) controls.add(n);
                }
                if(CallPolicy.matchesCall(t,targetName) || CallPolicy.matchesCall(d,targetName)) {
                    labels.add(n);
                    AccessibilityNodeInfo p=n;
                    for(int i=0;i<3 && p!=null;i++,p=p.getParent()) {
                        Rect hit=new Rect();
                        p.getBoundsInScreen(hit);
                        if(hit.isEmpty() || hit.width()>screen.width()/4 || hit.height()>screen.height()/7
                                || !CallPolicy.inHeaderSlot(hit.centerX(),hit.centerY(),screen.left,screen.top,
                                     screen.width(),screen.height(),true)) break;
                        if(actionable(p)) { named.add(p); break; }
                    }
                }
            }
        }
        for(int i=0;i<n.getChildCount();i++) inspectHeader(n.getChild(i),screen,named,controls,clickable,labels,anchors);
    }

    private boolean actionable(AccessibilityNodeInfo node) {
        return node.isVisibleToUser() && node.isEnabled() && !node.isEditable()
                && node.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
                && "com.openai.chatgpt".equals(label(node.getPackageName()));
    }

    private static boolean isMenu(String s) {
        return "Menu".equalsIgnoreCase(s) || "Abrir menu".equalsIgnoreCase(s)
                || "Open menu".equalsIgnoreCase(s) || "Abrir barra lateral".equalsIgnoreCase(s)
                || "Open sidebar".equalsIgnoreCase(s);
    }

    private static String label(CharSequence s) { return s==null ? "" : s.toString(); }
}
