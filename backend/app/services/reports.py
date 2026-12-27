# backend/app/services/reports.py
# Builds report rows and turns them into Excel (.xlsx) or PDF files.

from io import BytesIO

from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill
from openpyxl.utils import get_column_letter
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4, landscape
from reportlab.lib.styles import getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.platypus import Paragraph, SimpleDocTemplate, Spacer, Table, TableStyle

RECORD_COLUMNS = ["Date", "Employee ID", "Name", "Check-in", "Check-out", "Status",
                  "Late (min)", "Left early (min)", "Hours", "Overtime (h)", "In by", "Out by"]
SUMMARY_COLUMNS = ["Employee ID", "Name", "Present days", "Absent days", "Late arrivals",
                   "Early departures", "Missing checkouts", "Missing check-ins", "Total hours",
                   "Overtime (h)"]

STATUS_NAMES = {"PRESENT": "Present", "ABSENT": "Absent",
                "MISSING_CHECKOUT": "Missing checkout", "MISSING_CHECKIN": "Missing check-in"}


def _time(value):
    return value.strftime("%H:%M") if value else "-"


def record_row(r):
    return [r.attendance_date.isoformat(), r.employee_code, r.full_name,
            _time(r.check_in_time), _time(r.check_out_time),
            STATUS_NAMES.get(r.attendance_status, r.attendance_status),
            r.late_minutes, r.early_departure_minutes,
            float(r.working_hours) if r.working_hours is not None else "-",
            float(r.overtime_hours) if r.overtime_hours is not None else "-",
            r.verification_method or "-", r.checkout_verification_method or "-"]


def summary_row(s):
    return [s["employee_code"], s["full_name"], s["present_days"], s["absent_days"],
            s["late_arrivals"], s["early_departures"], s["missing_checkouts"], s["missing_checkins"],
            float(s["total_working_hours"]), float(s["total_overtime_hours"])]


def to_excel(title, subtitle, columns, rows):
    book = Workbook()
    sheet = book.active
    sheet.title = "Report"
    sheet.append([title])
    sheet["A1"].font = Font(bold=True, size=14)
    sheet.append([subtitle])
    sheet.append([])
    sheet.append(columns)
    for cell in sheet[4]:
        cell.font = Font(bold=True, color="FFFFFF")
        cell.fill = PatternFill("solid", fgColor="2F5496")
    for row in rows:
        sheet.append(row)
    for i, name in enumerate(columns, 1):
        widest = max([len(str(name))] + [len(str(r[i - 1])) for r in rows])
        sheet.column_dimensions[get_column_letter(i)].width = min(widest + 2, 40)
    sheet.freeze_panes = "A5"
    output = BytesIO()
    book.save(output)
    return output.getvalue()


def to_pdf(title, subtitle, columns, rows):
    output = BytesIO()
    document = SimpleDocTemplate(output, pagesize=landscape(A4), title=title,
                                 leftMargin=12 * mm, rightMargin=12 * mm,
                                 topMargin=12 * mm, bottomMargin=12 * mm)
    styles = getSampleStyleSheet()
    body = [[f"{c:.2f}" if isinstance(c, float) else str(c) for c in row] for row in rows] or [["No records"] + [""] * (len(columns) - 1)]
    table = Table([columns] + body, repeatRows=1)  # header repeats on every page
    table.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, 0), colors.HexColor("#2F5496")),
        ("TEXTCOLOR", (0, 0), (-1, 0), colors.white),
        ("FONTNAME", (0, 0), (-1, 0), "Helvetica-Bold"),
        ("FONTSIZE", (0, 0), (-1, -1), 8),
        ("GRID", (0, 0), (-1, -1), 0.25, colors.grey),
        ("ROWBACKGROUNDS", (0, 1), (-1, -1), [colors.white, colors.HexColor("#F2F2F2")]),
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
    ]))
    document.build([Paragraph(title, styles["Title"]), Paragraph(subtitle, styles["Normal"]),
                    Spacer(1, 6 * mm), table])
    return output.getvalue()
