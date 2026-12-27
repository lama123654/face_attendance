package com.example.attendancesystem.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.EmployeeDetail;
import com.example.attendancesystem.util.StatusStyle;

import java.util.ArrayList;
import java.util.List;

/** Shows employees as rows in a RecyclerView (a list that only draws visible rows). */
public class EmployeeAdapter extends RecyclerView.Adapter<EmployeeAdapter.Row> {

    public interface OnEmployeeClick {
        void onClick(EmployeeDetail employee);
    }

    private final List<EmployeeDetail> items = new ArrayList<>();
    private final OnEmployeeClick listener;

    public EmployeeAdapter(OnEmployeeClick listener) {
        this.listener = listener;
    }

    public void setItems(List<EmployeeDetail> employees) {
        items.clear();
        items.addAll(employees);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_employee, parent, false);
        return new Row(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Row row, int position) {
        EmployeeDetail e = items.get(position);
        row.name.setText(e.fullName);
        row.initial.setText(StatusStyle.initial(e.fullName));
        row.details.setText(e.employeeCode); // other details are shown after tapping the employee
        row.itemView.setOnClickListener(v -> listener.onClick(e));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Row extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView details;
        final TextView initial;

        Row(View view) {
            super(view);
            name = view.findViewById(R.id.textName);
            details = view.findViewById(R.id.textDetails);
            initial = view.findViewById(R.id.textInitial);
        }
    }
}
