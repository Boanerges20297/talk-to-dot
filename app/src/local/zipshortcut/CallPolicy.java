package br.com.bingo.chamada;

import java.util.Locale;

final class CallPolicy {
    private CallPolicy() {}
    static boolean validRequest(long started,long now) {
        return started>=0 && now>=started && now-started<30_000;
    }
    static boolean matchesComposer(String label,String dot) {
        return label!=null && (label.equals("Message "+dot) || label.equals("Mensagem para "+dot)
                || label.equals("Envie uma mensagem para "+dot) || label.equals("Enviar mensagem para "+dot) || label.equals("Mensagem para "+dot+"…")
                || label.equals("Message "+dot+"…"));
    }
    static boolean confirmsDot(boolean editableComposer,boolean composerLabel,boolean exactHeader) {
        return editableComposer || (composerLabel && exactHeader);
    }
    static boolean uniqueHeaderPair(int names,int controls,boolean aligned) {
        return names==1 && controls==1 && aligned;
    }
    static boolean isDotTab(String s) {
        return s!=null && (s.equalsIgnoreCase("Dot") || s.equalsIgnoreCase("Dots")
                || s.equalsIgnoreCase("Seu Dot") || s.equalsIgnoreCase("Your dot"));
    }
    static boolean inDotTabSlot(int x,int y,int left,int top,int width,int height) {
        return width>0 && height>0 && x>=left+width*2/5 && x<=left+width*3/5
                && y>=top+height*4/5 && y<top+height;
    }
    static boolean inHeaderSlot(int x,int y,int left,int top,int width,int height,boolean right) {
        if(width<=0 || height<=0 || y<top || y>=top+height/5) return false;
        return right ? x>=left+width*4/5 && x<left+width : x>=left && x<left+width/5;
    }
    static boolean matchesCall(String label,String dot) {
        if(label==null) return false;
        String s=label.trim().toLowerCase(Locale.ROOT);
        String name=dot.toLowerCase(Locale.ROOT);
        return s.equals("call "+name) || s.equals("ligar para "+name)
                || s.equals("start a call") || s.equals("start call")
                || s.equals("iniciar chamada") || s.equals("ligar")
                || s.equals("ligar para o "+name) || s.equals("iniciar chamada com "+name)
                || s.equals("chamada de voz") || s.equals("iniciar chamada de voz")
                || s.equals("start voice call") || s.equals("call") || s.equals("chamada");
    }
}
