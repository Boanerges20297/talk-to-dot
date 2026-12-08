package br.com.bingo.chamada;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setFitsSystemWindows(true);
        int p=(int)(24*getResources().getDisplayMetrics().density);
        layout.setPadding(p,p,p,p);
        TextView title = new TextView(this);
        title.setText("Bingo Chamada");
        title.setTextSize(28);
        layout.addView(title);
        TextView info = new TextView(this);
        info.setText("Abre seu Dot no ChatGPT oficial e tenta iniciar a chamada. Ative o serviço em Acessibilidade uma vez. Ele só atua no ChatGPT após tocar num botão abaixo. Se não identificar a chamada com segurança, não toca em nada.");
        info.setTextSize(16);
        layout.addView(info);
        add(layout,"Ligar para meu Dot (teste)",() -> openDot(true));
        add(layout,"Só abrir meu Dot",() -> openDot(false));
        add(layout,"Escolher meu Dot",() -> startActivity(new Intent(this,SettingsActivity.class)));
        add(layout,"Abrir configurações de Acessibilidade",() -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        add(layout,"Copiar diagnóstico",() -> {
            String report=getSharedPreferences("shortcut",0).getString("report","");
            if(report.isEmpty()) { note("Ainda não há um teste registrado."); return; }
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                    android.content.ClipData.newPlainText("Bingo Chamada",report));
            note("Diagnóstico copiado. Não inclui mensagens.");
        });
        setContentView(layout);
    }

    private void add(LinearLayout layout,String label,Runnable action) {
        Button button=new Button(this);
        button.setAllCaps(false);
        button.setText(label);
        button.setOnClickListener(v -> action.run());
        layout.addView(button);
    }

    private boolean isEnabled() {
        String enabled=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName expected=new ComponentName(this,ZipService.class);
        if (enabled==null) return false;
        for(String item:enabled.split(":")) if(expected.equals(ComponentName.unflattenFromString(item))) return true;
        return false;
    }

    private void openDot(boolean call) {
        if(getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            note("Desbloqueie o celular para continuar.");
            return;
        }
        if(!isEnabled() || ZipService.instance==null) {
            note("Ative Bingo Chamada em Acessibilidade e tente de novo.");
            return;
        }
        Intent i=getPackageManager().getLaunchIntentForPackage("com.openai.chatgpt");
        if(i==null) { note("O app oficial do ChatGPT não está instalado."); return; }
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        ZipService service=ZipService.instance;
        try {
            Intent dots=new Intent(Intent.ACTION_VIEW,Uri.parse("https://chatgpt.com/dots"))
                    .addCategory(Intent.CATEGORY_BROWSABLE).setPackage("com.openai.chatgpt")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(dots);
            } catch(android.content.ActivityNotFoundException | SecurityException unsupported) {
                startActivity(i);
            }
            service.arm(call,SystemClock.elapsedRealtime());
            finish();
        } catch(android.content.ActivityNotFoundException | SecurityException e) {
            note("Não consegui abrir o ChatGPT.");
        }
    }

    private void note(String message) {
        Toast.makeText(this,message,Toast.LENGTH_LONG).show();
    }
}
