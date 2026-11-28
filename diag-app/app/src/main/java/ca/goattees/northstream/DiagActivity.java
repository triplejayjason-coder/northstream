package ca.goattees.northstream;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class DiagActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView textView = new TextView(this);
        textView.setText("NorthStream Diagnostic — package registered OK");
        textView.setTextSize(24);
        setContentView(textView);
    }
}
