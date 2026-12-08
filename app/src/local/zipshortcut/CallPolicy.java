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
    static boolean matchesCall(String label,String dot) {
        if(label==null) return false;
        String s=label.trim().toLowerCase(Locale.ROOT);
        String name=dot.toLowerCase(Locale.ROOT);
        return s.equals("call "+name) || s.equals("ligar para "+name)
                || s.equals("start a call") || s.equals("start call")
                || s.equals("iniciar chamada") || s.equals("ligar")
                || s.equals("ligar para o "+name) || s.equals("iniciar chamada com "+name)
                || s.equals("chamada de voz") || s.equals("iniciar chamada de voz")
                || s.equals("start voice call");
    }
}
