package io.github.randomuser005.droid4linux.integration;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class Main extends Activity {
    private TextView status;
    private TextView label(LinearLayout layout, String value, int size) {
        TextView text = new TextView(this);
        text.setTextSize(size);
        text.setText(value);
        text.setPadding(0, 12, 0, 20);
        layout.addView(text);
        return text;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        label(panel,getString(R.string.folders),25);
        status = label(panel,getString(R.string.offline),16);
        label(panel,getString(R.string.instructions),16);
        Button open = new Button(this);
        open.setText(R.string.open);
        panel.addView(open);
        open.setOnClickListener(v -> {
            Intent browse = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            browse.addCategory(Intent.CATEGORY_OPENABLE);
            browse.setType("*/*");
            browse.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri(LinuxFiles.AUTHORITY,"root"));
            startActivityForResult(browse,1);
        });
        label(panel,getString(R.string.target),14);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(panel);
        setContentView(scroll);
    }
    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req,result,data);
        if (result==RESULT_OK && data!=null && data.getData()!=null) {
            Intent view = new Intent(Intent.ACTION_VIEW,data.getData());
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (view.resolveActivity(getPackageManager())!=null) startActivity(view);
        }
    }
    @Override public void onResume() {
        super.onResume();
        new Thread(() -> {
            try {
                int count=LinuxFiles.list("root").length();
                runOnUiThread(() -> status.setText(getString(R.string.status,count)));
            } catch (Exception e) { runOnUiThread(() -> status.setText(R.string.offline)); }
        }).start();
    }
}
