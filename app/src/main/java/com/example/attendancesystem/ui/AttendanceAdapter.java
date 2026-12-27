package com.example.attendancesystem.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.util.AttendanceLabels;
import com.example.attendancesystem.util.TimeFormat;

import java.util.ArrayList;
import java.util.List;

/** Rows of attendance records. Missing checkouts are highlighted in red. */
public class AttendanceAdapter extends RecyclerView.Adapter<AttendanceAdapter.Row> {

    public interface OnRecordClick {
        void onClick(AttendanceRecord record);
    }

    private final List<AttendanceRecord> items = new ArrayList<>();
    private final OnRecordClick listener;

    public AttendanceAdapter(OnRecordClick listener) {
        this.listener = listener;
    }

    public void setItems(List<AttendanceRecord> records) {
        items.clear();
        items.addAll(records);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Row(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_attendance, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Row row, int position) {
        AttendanceRecord r = items.get(position);
        Context context = row.itemView.getContext();

        row.top.setText(context.getString(R.string.record_top, r.attendanceDate, r.fullName, r.employeeCode));
        String hours = r.workingHours == null ? "—" : r.workingHours;
        String overtime = r.overtimeHours == null ? "—" : r.overtimeHours;
        row.middle.setText(context.getString(R.string.record_middle,
                TimeFormat.time(r.checkInTime), TimeFormat.time(r.checkOutTime), hours, overtime));
        row.status.setText(AttendanceLabels.status(context, r));
        row.status.setTextColor(AttendanceLabels.isMissingCheckout(r) || AttendanceLabels.isMissingCheckin(r)
                ? ContextCompat.getColor(context, android.R.color.holo_red_dark)
                : row.middle.getCurrentTextColor());
        row.methods.setText(context.getString(R.string.record_methods,
                r.verificationMethod == null ? "—" : r.verificationMethod,
                r.checkoutVerificationMethod == null ? "—" : r.checkoutVerificationMethod));
        row.itemView.setOnClickListener(v -> listener.onClick(r));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Row extends RecyclerView.ViewHolder {
        final TextView top, middle, status, methods;

        Row(View view) {
            super(view);
            top = view.findViewById(R.id.textTop);
            middle = view.findViewById(R.id.textMiddle);
            status = view.findViewById(R.id.textStatus);
            methods = view.findViewById(R.id.textMethods);
        }
    }
}
