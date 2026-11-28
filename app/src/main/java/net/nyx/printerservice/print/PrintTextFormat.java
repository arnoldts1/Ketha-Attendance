package net.nyx.printerservice.print;

import android.os.Parcel;
import android.os.Parcelable;

public class PrintTextFormat implements Parcelable {
    public int textSize = 24;
    public boolean underline = false;
    public int align = 0; // 0: Left, 1: Center, 2: Right
    public int font = 0;
    public int style = 0;
    public int lineSpacing = 0;

    public PrintTextFormat() {}

    public void setTextSize(int textSize) { this.textSize = textSize; }
    public int getTextSize() { return textSize; }

    public void setUnderline(boolean underline) { this.underline = underline; }
    public boolean isUnderline() { return underline; }

    public void setAlign(int align) { this.align = align; }
    public int getAlign() { return align; }

    public void setFont(int font) { this.font = font; }
    public int getFont() { return font; }

    public void setStyle(int style) { this.style = style; }
    public int getStyle() { return style; }

    public void setLineSpacing(int lineSpacing) { this.lineSpacing = lineSpacing; }
    public int getLineSpacing() { return lineSpacing; }

    protected PrintTextFormat(Parcel in) {
        textSize = in.readInt();
        underline = in.readByte() != 0;
        align = in.readInt();
        font = in.readInt();
        style = in.readInt();
        if (in.dataAvail() > 0) {
            lineSpacing = in.readInt();
        }
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(textSize);
        dest.writeByte((byte) (underline ? 1 : 0));
        dest.writeInt(align);
        dest.writeInt(font);
        dest.writeInt(style);
        dest.writeInt(lineSpacing);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<PrintTextFormat> CREATOR = new Creator<PrintTextFormat>() {
        @Override
        public PrintTextFormat createFromParcel(Parcel in) {
            return new PrintTextFormat(in);
        }

        @Override
        public PrintTextFormat[] newArray(int size) {
            return new PrintTextFormat[size];
        }
    };
}
