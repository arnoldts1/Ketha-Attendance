package net.nyx.printerservice.print;

import android.graphics.Bitmap;
import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

public interface IPrinterService extends IInterface {

    abstract static class Stub extends Binder implements IPrinterService {
        private static final String DESCRIPTOR = "net.nyx.printerservice.print.IPrinterService";

        public static final int TRANSACTION_getServiceVersion = 1;
        public static final int TRANSACTION_getPrinterVersion = 2;
        public static final int TRANSACTION_getPrinterModel = 3;
        public static final int TRANSACTION_getPrinterStatus = 4;
        public static final int TRANSACTION_paperOut = 5;
        public static final int TRANSACTION_paperBack = 6;
        public static final int TRANSACTION_printText = 7;
        public static final int TRANSACTION_printBitmap = 8;
        public static final int TRANSACTION_printBarcode = 9;
        public static final int TRANSACTION_printQrCode = 10;
        public static final int TRANSACTION_sendRawData = 11;

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static IPrinterService asInterface(IBinder obj) {
            if (obj == null) return null;
            IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
            if (iin != null && iin instanceof IPrinterService) {
                return (IPrinterService) iin;
            }
            return new Proxy(obj);
        }

        @Override
        public IBinder asBinder() {
            return this;
        }

        @Override
        public boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            return super.onTransact(code, data, reply, flags);
        }

        private static class Proxy implements IPrinterService {
            private final IBinder mRemote;

            Proxy(IBinder remote) {
                mRemote = remote;
            }

            @Override
            public IBinder asBinder() {
                return mRemote;
            }

            @Override
            public String getServiceVersion() throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                String _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    mRemote.transact(TRANSACTION_getServiceVersion, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readString();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int getPrinterVersion(String[] ver) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    mRemote.transact(TRANSACTION_getPrinterVersion, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                    if (ver != null && ver.length > 0) {
                        _reply.readStringArray(ver);
                    }
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int getPrinterModel(String[] model) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    mRemote.transact(TRANSACTION_getPrinterModel, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                    if (model != null && model.length > 0) {
                        _reply.readStringArray(model);
                    }
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int getPrinterStatus() throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    mRemote.transact(TRANSACTION_getPrinterStatus, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int paperOut(int px) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(px);
                    mRemote.transact(TRANSACTION_paperOut, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int paperBack(int px) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(px);
                    mRemote.transact(TRANSACTION_paperBack, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int printText(String text, PrintTextFormat textFormat) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeString(text);
                    if (textFormat != null) {
                        _data.writeInt(1);
                        textFormat.writeToParcel(_data, 0);
                    } else {
                        _data.writeInt(0);
                    }
                    mRemote.transact(TRANSACTION_printText, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int printBitmap(Bitmap bitmap, int type, int align) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    if (bitmap != null) {
                        _data.writeInt(1);
                        bitmap.writeToParcel(_data, 0);
                    } else {
                        _data.writeInt(0);
                    }
                    _data.writeInt(type);
                    _data.writeInt(align);
                    mRemote.transact(TRANSACTION_printBitmap, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int printBarcode(String content, int width, int height, int textPosition, int align) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeString(content);
                    _data.writeInt(width);
                    _data.writeInt(height);
                    _data.writeInt(textPosition);
                    _data.writeInt(align);
                    mRemote.transact(TRANSACTION_printBarcode, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int printQrCode(String content, int width, int height, int align) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeString(content);
                    _data.writeInt(width);
                    _data.writeInt(height);
                    _data.writeInt(align);
                    mRemote.transact(TRANSACTION_printQrCode, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }

            @Override
            public int sendRawData(byte[] data) throws RemoteException {
                Parcel _data = Parcel.obtain();
                Parcel _reply = Parcel.obtain();
                int _result;
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeByteArray(data);
                    mRemote.transact(TRANSACTION_sendRawData, _data, _reply, 0);
                    _reply.readException();
                    _result = _reply.readInt();
                } finally {
                    _reply.recycle();
                    _data.recycle();
                }
                return _result;
            }
        }
    }

    String getServiceVersion() throws RemoteException;
    int getPrinterVersion(String[] ver) throws RemoteException;
    int getPrinterModel(String[] model) throws RemoteException;
    int getPrinterStatus() throws RemoteException;
    int paperOut(int px) throws RemoteException;
    int paperBack(int px) throws RemoteException;
    int printText(String text, PrintTextFormat textFormat) throws RemoteException;
    int printBitmap(Bitmap bitmap, int type, int align) throws RemoteException;
    int printBarcode(String content, int width, int height, int textPosition, int align) throws RemoteException;
    int printQrCode(String content, int width, int height, int align) throws RemoteException;
    int sendRawData(byte[] data) throws RemoteException;
}
