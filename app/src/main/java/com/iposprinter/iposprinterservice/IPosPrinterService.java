package com.iposprinter.iposprinterservice;

import android.graphics.Bitmap;

public interface IPosPrinterService extends android.os.IInterface {
    abstract static class Stub extends android.os.Binder implements IPosPrinterService {
        private static final String DESCRIPTOR = "com.iposprinter.iposprinterservice.IPosPrinterService";
        static final int TRANSACTION_getPrinterStatus = 1;
        static final int TRANSACTION_printerInit = 2;
        static final int TRANSACTION_setPrinterPrintFontSize = 3;
        static final int TRANSACTION_setPrinterPrintAlignment = 4;
        static final int TRANSACTION_printSpecifiedTypeText = 5;
        static final int TRANSACTION_printBlankLines = 6;
        static final int TRANSACTION_printBitmap = 8;
        static final int TRANSACTION_sendUserCMDData = 10;
        static final int TRANSACTION_printerPerformPrint = 11;

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static IPosPrinterService asInterface(android.os.IBinder obj) {
            if (obj == null) return null;
            android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
            if (iin != null && iin instanceof IPosPrinterService) {
                return (IPosPrinterService) iin;
            }
            return new Proxy(obj);
        }

        @Override
        public android.os.IBinder asBinder() {
            return this;
        }

        @Override
        public boolean onTransact(int code, android.os.Parcel data, android.os.Parcel reply, int flags) throws android.os.RemoteException {
            return super.onTransact(code, data, reply, flags);
        }

        private static class Proxy implements IPosPrinterService {
            private final android.os.IBinder mRemote;
            Proxy(android.os.IBinder remote) { mRemote = remote; }
            @Override public android.os.IBinder asBinder() { return mRemote; }

            @Override public int getPrinterStatus() throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    mRemote.transact(TRANSACTION_getPrinterStatus, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally { _reply.recycle(); _data.recycle(); }
                return _result;
            }

            @Override public void printerInit(IPosPrinterCallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printerInit, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void setPrinterPrintFontSize(int fontSize, IPosPrinterCallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(fontSize);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_setPrinterPrintFontSize, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void setPrinterPrintAlignment(int alignment, IPosPrinterCallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(alignment);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_setPrinterPrintAlignment, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void printSpecifiedTypeText(String text, String typeface, int fontSize, IPosPrinterCallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeString(text);
                    _data.writeString(typeface);
                    _data.writeInt(fontSize);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printSpecifiedTypeText, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void printBlankLines(int lines, int height, IPosPrinterCallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(lines);
                    _data.writeInt(height);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printBlankLines, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void printBitmap(int alignment, int bitmapSize, Bitmap bitmap, IPosPrinterCallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(alignment);
                    _data.writeInt(bitmapSize);
                    if (bitmap != null) {
                        _data.writeInt(1);
                        bitmap.writeToParcel(_data, 0);
                    } else {
                        _data.writeInt(0);
                    }
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printBitmap, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void sendUserCMDData(byte[] data, IPosPrinterCallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeByteArray(data);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_sendUserCMDData, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void printerPerformPrint(int feedLines, IPosPrinterCallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(feedLines);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printerPerformPrint, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }
        }
    }

    int getPrinterStatus() throws android.os.RemoteException;
    void printerInit(IPosPrinterCallback callback) throws android.os.RemoteException;
    void setPrinterPrintFontSize(int fontSize, IPosPrinterCallback callback) throws android.os.RemoteException;
    void setPrinterPrintAlignment(int alignment, IPosPrinterCallback callback) throws android.os.RemoteException;
    void printSpecifiedTypeText(String text, String typeface, int fontSize, IPosPrinterCallback callback) throws android.os.RemoteException;
    void printBlankLines(int lines, int height, IPosPrinterCallback callback) throws android.os.RemoteException;
    void printBitmap(int alignment, int bitmapSize, Bitmap bitmap, IPosPrinterCallback callback) throws android.os.RemoteException;
    void sendUserCMDData(byte[] data, IPosPrinterCallback callback) throws android.os.RemoteException;
    void printerPerformPrint(int feedLines, IPosPrinterCallback callback) throws android.os.RemoteException;
}
