package tv.orbit.launcher;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import static tv.orbit.launcher.Stage.*;

/** Platform IME, hardware keyboard and directional focus share the same single-line field. */
final class OrbitNameDialog {
    interface Result { void accept(String value); }
    private final MainActivity host;
    private final float scale;
    final Dialog dialog;
    private int px(int value){return Math.round(value*scale);}
    OrbitNameDialog(MainActivity a,String title,String value,Result result) {
        host=a;
        View root=a.getWindow().getDecorView();
        scale=Math.min(root.getWidth()/960f,root.getHeight()/540f);
        dialog=new Dialog(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(.75f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        LinearLayout body=new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setBackground(surface(0xff191d25,14));
        body.setPadding(px(24),px(20),px(24),px(17));
        TextView header=new TextView(a);
        header.setText(title);header.setTextColor(FG);
        header.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(23));
        header.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        body.addView(header,-1,px(38));
        EditText field=new EditText(a);
        field.setSingleLine(true);field.setSelectAllOnFocus(true);
        field.setPadding(px(4),0,px(4),0);
        field.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        field.setBackgroundTintList(android.content.res.ColorStateList.valueOf(FG));
        field.setHint("Название");field.setHintTextColor(SUB);field.setTextColor(FG);
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(20));
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        int imeOptions=EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        if(android.os.Build.VERSION.SDK_INT>=26)imeOptions|=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
        field.setImeOptions(imeOptions);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(36)});
        field.setText(value);
        body.addView(field,-1,px(54));
        LinearLayout actions=new LinearLayout(a);
        actions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        TextView cancel=button("Отмена"),ok=button("Готово");
        actions.addView(cancel,px(116),px(40));
        actions.addView(ok,px(116),px(40));
        body.addView(actions,-1,px(58));
        Runnable accept=()->{
            String name=field.getText().toString().trim().replaceAll("\\s+"," ");
            if(name.isEmpty()){
                field.requestFocus();field.setError("Введите название");return;
            }
            dialog.dismiss();
            result.accept(name);
        };
        cancel.setOnClickListener(v->dialog.dismiss());
        ok.setOnClickListener(v->accept.run());
        field.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_DONE ||
                event!=null && (event.getKeyCode()==KeyEvent.KEYCODE_ENTER || event.getKeyCode()==KeyEvent.KEYCODE_NUMPAD_ENTER)){
                if(event==null || event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)accept.run();
                return true;
            }
            return false;
        });
        dialog.setContentView(body);
        w.setLayout(px(480),WindowManager.LayoutParams.WRAP_CONTENT);
        field.requestFocus();
        dialog.show();
    }
    private GradientDrawable surface(int color,int radius) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(px(radius));return shape;
    }
    private TextView button(String title) {
        TextView v=new TextView(host);
        v.setText(title);v.setGravity(Gravity.CENTER);v.setFocusable(true);
        v.setIncludeFontPadding(false);
        if(android.os.Build.VERSION.SDK_INT>=26)v.setDefaultFocusHighlightEnabled(false);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(17));v.setTextColor(FG);
        v.setOnFocusChangeListener((view,active)->{
            v.setBackground(surface(active?Color.WHITE:Color.TRANSPARENT,20));
            v.setTextColor(active?BG:FG);
        });
        return v;
    }
}
