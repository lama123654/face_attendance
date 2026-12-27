# backend/app/routes/reports.py
# Attendance reports for admins, as JSON (shown in the app), Excel or PDF.
#
# Daily, weekly and monthly reports are the same report with a different
# date range: the app fills in date_from and date_to.
# An individual employee report is any report with employee_id set.

from collections import defaultdict
from datetime import date
from typing import Literal, Optional

from fastapi import APIRouter, Depends, HTTPException, Query
from fastapi.responses import Response
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import Attendance, Employee, OfficeSettings
from app.routes.attendance import _record
from app.services.processing import process_attendance
from app.services.reports import (
    RECORD_COLUMNS, SUMMARY_COLUMNS, record_row, summary_row, to_excel, to_pdf,
)
from app.services.summary import summarize
from app.utils.clock import now
from app.utils.dependencies import get_current_admin
from app.utils.security import format_employee_code

router = APIRouter(prefix="/reports", tags=["Reports (admin)"],
                   dependencies=[Depends(get_current_admin)])

ReportType = Literal["attendance", "summary", "late", "early_departure",
                     "missing_checkout", "overtime", "absent", "missing_checkin"]

TITLES = {
    "attendance": "Attendance Report",
    "summary": "Attendance Summary by Employee",
    "late": "Late Arrival Report",
    "early_departure": "Early Departure Report",
    "missing_checkout": "Missing Checkout Report",
    "overtime": "Overtime Report",
    "absent": "Absence Report",
    "missing_checkin": "Missing Check-in Report",
}

FILTERS = {
    "late": lambda r: r.late_minutes > 0,
    "early_departure": lambda r: r.early_departure_minutes > 0,
    "missing_checkout": lambda r: r.attendance_status == "MISSING_CHECKOUT",
    "overtime": lambda r: (r.overtime_hours or 0) > 0,
    "absent": lambda r: r.attendance_status == "ABSENT",
    "missing_checkin": lambda r: r.attendance_status == "MISSING_CHECKIN",
}


@router.get("")
def attendance_report(
    report_type: ReportType = "attendance",
    date_from: date = Query(..., description="First day, e.g. 2026-12-01"),
    date_to: date = Query(..., description="Last day, e.g. 2026-12-31"),
    employee_id: Optional[int] = Query(None, description="Only this employee"),
    file_format: Literal["json", "xlsx", "pdf"] = "json",
    db: Session = Depends(get_db),
):
    if date_to < date_from:
        raise HTTPException(status_code=422, detail="date_to must be on or after date_from")
    if (date_to - date_from).days > 366:
        raise HTTPException(status_code=422, detail="Please choose a range of one year or less")
    if employee_id is not None and db.get(Employee, employee_id) is None:
        raise HTTPException(status_code=404, detail="Employee not found")

    process_attendance(db, db.get(OfficeSettings, 1))
    query = (select(Attendance, Employee)
             .join(Employee, Employee.employee_id == Attendance.employee_id)
             .where(Attendance.attendance_date.between(date_from, date_to))
             .order_by(Attendance.attendance_date, Employee.employee_id))
    if employee_id is not None:
        query = query.where(Attendance.employee_id == employee_id)
    pairs = db.execute(query).all()

    if report_type == "summary":
        by_employee = defaultdict(list)
        names = {}
        for record, employee in pairs:
            by_employee[employee.employee_id].append(record)
            names[employee.employee_id] = employee.full_name
        items = [{"employee_id": i, "employee_code": format_employee_code(i),
                  "full_name": names[i], **summarize(recs)}
                 for i, recs in sorted(by_employee.items())]
        columns = SUMMARY_COLUMNS
        rows = [summary_row(item) for item in items]
    else:
        keep = FILTERS.get(report_type, lambda r: True)
        items = [_record(r, e) for r, e in pairs if keep(r)]
        columns = RECORD_COLUMNS
        rows = [record_row(i) for i in items]

    title = TITLES[report_type]
    subtitle = f"{date_from} to {date_to}"
    if employee_id is not None:
        subtitle += f" | {format_employee_code(employee_id)}"
    subtitle += f" | Generated {now().strftime('%Y-%m-%d %H:%M')}"

    if file_format == "json":
        return {"title": title, "subtitle": subtitle, "count": len(items), "rows": items}

    filename = f"{report_type}_{date_from}_{date_to}.{file_format}"
    if file_format == "xlsx":
        content = to_excel(title, subtitle, columns, rows)
        media = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    else:
        content = to_pdf(title, subtitle, columns, rows)
        media = "application/pdf"
    return Response(content=content, media_type=media,
                    headers={"Content-Disposition": f'attachment; filename="{filename}"'})
