package ca.goattees.northstream;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/**
 * Diagnostic activity: proves only that the package registered and
 * launched. No network, no backend, no permissions, no libraries.
 */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView textView = new TextView(this);
        textView.setText("NorthStream diagnostic — install OK");
        textView.setTextSize(32);
        textView.setGravity(Gravity.CENTER);
        setContentView(textView);
    }
}
