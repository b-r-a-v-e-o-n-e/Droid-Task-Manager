package org.widelogic.droidtask;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.*;
// Draw sampled history without connecting unavailable (NaN) values.
final class Spark extends View {
    private final Paint p=new Paint(3);private final List<Double> points;private final int ink,grid;private final double max;
    Spark(Context c,List<Double> points,int ink,int grid,double max){super(c);this.points=points;this.ink=ink;this.grid=grid;this.max=max;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),pad=3; p.setStrokeWidth(1);p.setColor(grid);p.setStyle(Paint.Style.STROKE);for(int i=0;i<4;i++){float y=pad+(h-2*pad)*i/3;c.drawLine(0,y,w,y,p);}if(points.size()<2)return;
        double scale=max;if(scale<=0){scale=1;for(double v:points)if(Double.isFinite(v))scale=Math.max(scale,v);}
        Path line=new Path();boolean open=false;int count=points.size();for(int i=0;i<count;i++){double v=points.get(i);if(!Double.isFinite(v)){open=false;continue;}float x=pad+(w-2*pad)*i/Math.max(1,count-1),y=pad+(h-2*pad)*(float)(1-Math.max(0,Math.min(1,v/scale)));if(open)line.lineTo(x,y);else line.moveTo(x,y);open=true;}
        p.setColor(ink);p.setStrokeWidth(3.2f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);c.drawPath(line,p);p.setStyle(Paint.Style.FILL);for(int i=0;i<count;i++){double v=points.get(i);if(!Double.isFinite(v))continue;if((i==0||!Double.isFinite(points.get(i-1)))&&(i==count-1||!Double.isFinite(points.get(i+1)))){float x=pad+(w-2*pad)*i/Math.max(1,count-1),y=pad+(h-2*pad)*(float)(1-Math.max(0,Math.min(1,v/scale)));c.drawCircle(x,y,2.4f,p);}}
    }
}
