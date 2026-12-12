package com.github.kr328.clash.common.util

import android.os.Binder
import android.os.Parcel
import android.os.Parcelable

private const val TRANSACTION_GET_ITEMS = 10

private class SliceParcelableListBpBinder(
    private val list: List<Parcelable>,
    private val flags: Int
) : Binder() {
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, tFlags: Int): Boolean {
        if (code != TRANSACTION_GET_ITEMS) return super.onTransact(code, data, reply, flags)
        reply ?: return false

        val offset = data.readInt()
        val end = (offset + data.readInt()).coerceAtMost(list.size)
        reply.writeInt(end - offset)
        for (i in offset until end) list[i].writeToParcel(reply, flags)
        return true
    }
}

fun <T : Parcelable> List<T>.writeToParcelSlice(parcel: Parcel, flags: Int) {
    parcel.writeInt(size)
    parcel.writeStrongBinder(SliceParcelableListBpBinder(this, flags))
}

fun <T : Parcelable> Parcelable.Creator<T>.createListFromParcelSlice(
    parcel: Parcel,
    flags: Int,
    chunk: Int,
): List<T> {
    val total = parcel.readInt()
    val remote = parcel.readStrongBinder()
    val result = ArrayList<T>(total)

    while (result.size < total) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInt(result.size)
            data.writeInt(chunk)
            if (!remote.transact(TRANSACTION_GET_ITEMS, data, reply, flags)) break

            val size = reply.readInt()
            if (size <= 0) break
            repeat(size) { result.add(createFromParcel(reply)) }
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    return result
}
