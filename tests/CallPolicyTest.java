package br.com.bingo.chamada;

public final class CallPolicyTest {
    private static void check(boolean value) { if(!value) throw new AssertionError(); }
    public static void main(String[] args) {
        check(CallPolicy.validRequest(100,100));
        check(CallPolicy.validRequest(100,30099));
        check(!CallPolicy.validRequest(100,30100));
        check(!CallPolicy.validRequest(100,99));
        check(!CallPolicy.validRequest(-1,5));
        check(CallPolicy.matchesComposer("Message Bingo","Bingo"));
        check(CallPolicy.matchesComposer("Mensagem para Bingo","Bingo"));
        check(!CallPolicy.matchesComposer("Message Bingo 2","Bingo"));
        check(!CallPolicy.matchesComposer(null,"Bingo"));
        check(CallPolicy.matchesCall("Ligar para Bingo","Bingo"));
        check(CallPolicy.matchesCall("Iniciar chamada","Bingo"));
        check(!CallPolicy.matchesCall("Start voice mode","Bingo"));
        check(!CallPolicy.matchesCall("Call somebody else","Bingo"));
        check(!CallPolicy.matchesCall("End call","Bingo"));
        check(!CallPolicy.matchesCall(null,"Bingo"));
        check(CallPolicy.matchesComposer("Envie uma mensagem para Bingo","Bingo"));
        check(!CallPolicy.matchesComposer("Envie uma mensagem para Outro","Bingo"));
        check(CallPolicy.matchesCall("Ligar para o Bingo","Bingo"));
        check(CallPolicy.matchesCall("Iniciar chamada de voz","Bingo"));
        check(!CallPolicy.matchesCall("Encerrar chamada de voz","Bingo"));
        check(CallPolicy.matchesCall("Call","Bingo"));
        check(CallPolicy.inHeaderSlot(863,176,0,0,940,2048,true));
        check(CallPolicy.inHeaderSlot(78,176,0,0,940,2048,false));
        check(!CallPolicy.inHeaderSlot(843,1760,0,0,940,2048,true));
        check(!CallPolicy.inHeaderSlot(471,270,0,0,940,2048,true));
        check(!CallPolicy.inHeaderSlot(940,176,0,0,940,2048,true));
        check(CallPolicy.isDotTab("Dot"));
        check(CallPolicy.isDotTab("Seu Dot"));
        check(!CallPolicy.isDotTab("Conversa sobre Dots"));
        check(CallPolicy.inDotTabSlot(470,1880,0,0,940,2048));
        check(!CallPolicy.inDotTabSlot(238,1880,0,0,940,2048));
        check(!CallPolicy.inDotTabSlot(470,195,0,0,940,2048));
        check(CallPolicy.confirmsDot(false,true,true));
        check(!CallPolicy.confirmsDot(false,true,false));
        check(!CallPolicy.confirmsDot(false,false,true));
        check(CallPolicy.confirmsDot(true,false,false));
        check(CallPolicy.uniqueHeaderPair(1,1,true));
        check(!CallPolicy.uniqueHeaderPair(1,1,false));
        check(!CallPolicy.uniqueHeaderPair(2,1,true));
        check(!CallPolicy.uniqueHeaderPair(1,2,true));
        System.out.println("40 verificações passaram.");
    }
}
