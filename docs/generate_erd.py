from pathlib import Path


PAGE_WIDTH = 900
PAGE_HEIGHT = 640
commands = []


def text(x, y, value, size=9, color=(0.12, 0.12, 0.18), bold=False):
    escaped = value.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    font = "F2" if bold else "F1"
    commands.append(
        f"{color[0]} {color[1]} {color[2]} rg BT /{font} {size} Tf "
        f"{x} {y} Td ({escaped}) Tj ET"
    )


def line(x1, y1, x2, y2, label=None, label_x=None, label_y=None):
    commands.append(
        f"0.43 0.42 0.5 RG 1.2 w {x1} {y1} m {x2} {y2} l S"
    )
    if label:
        text(label_x if label_x is not None else (x1 + x2) / 2,
             label_y if label_y is not None else (y1 + y2) / 2,
             label, 8, (0.25, 0.24, 0.32))


def entity(x, y, title, fields, width=180):
    header_height = 24
    row_height = 15
    height = header_height + row_height * len(fields) + 10
    commands.append(f"0.86 0.83 0.96 rg {x} {y + height - header_height} {width} {header_height} re f")
    commands.append(f"0.86 0.85 0.9 RG 1 w {x} {y} {width} {height} re S")
    text(x + 9, y + height - 16, title, 11, (0.23, 0.16, 0.45), True)
    for index, field in enumerate(fields):
        text(x + 9, y + height - header_height - 13 - index * row_height,
             field, 8, (0.16, 0.16, 0.2))
    return height


text(38, 604, "AI Diet and Health Monitoring - Firestore ERD", 18,
     (0.23, 0.16, 0.45), True)
text(38, 585, "Logical data model; nested Firestore collections are shown as related entities.", 9)

# Draw relationships behind the entities.
line(220, 481, 280, 481, "1 : 1", 235, 488)
line(220, 443, 280, 363, "1 : 1", 238, 405)
line(120, 400, 120, 301, "1 : many", 127, 346)
line(220, 520, 520, 520, "1 : many", 350, 527)
line(700, 477, 720, 477, "1 : many", 688, 487)
line(610, 445, 610, 306, "1 : many", 617, 369)
line(220, 425, 520, 260, "1 : many", 350, 334)
line(220, 407, 280, 157, "1 : 0..1", 231, 278)

entity(40, 400, "users", [
    "PK uid",
    "username, email (unique)",
    "phone, emailVerified",
    "name, createdAt",
])
entity(280, 440, "usernames", [
    "PK username",
    "FK uid -> users.uid",
])
entity(280, 310, "health profile (local)", [
    "PK/FK uid -> users.uid",
    "height, weight, sex",
    "activityLevel, calorieGoal",
])
entity(40, 190, "food entries (local)", [
    "PK entryId",
    "date, name, meal",
    "calories, carbs, protein, fat",
])
entity(520, 440, "communityPosts", [
    "PK postId",
    "FK uid -> users.uid",
    "username, text, imageUrl",
    "createdAt",
])
entity(720, 440, "comments (subcollection)", [
    "PK commentId",
    "FK postId -> communityPosts",
    "FK uid -> users.uid",
    "text, createdAt",
], width=160)
entity(520, 220, "reactions (subcollection)", [
    "PK/FK uid -> users.uid",
    "FK postId -> communityPosts",
    "reaction, updatedAt",
])
entity(280, 110, "appRatings", [
    "PK/FK uid -> users.uid",
    "rating (1..5), review",
    "updatedAt",
])

text(40, 27, "PK = document ID / primary key; FK = reference. Food entries are stored locally on device.", 8)
text(40, 14, "Community photos are stored by the configured Cloudinary upload preset; only the secure URL is saved in Firestore.", 8)


def make_pdf():
    stream = "\n".join(commands).encode("ascii")
    objects = [
        b"<< /Type /Catalog /Pages 2 0 R >>",
        b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        (
            f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {PAGE_WIDTH} {PAGE_HEIGHT}] "
            "/Resources << /Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>"
        ).encode("ascii"),
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>",
        (
            f"<< /Length {len(stream)} >>\nstream\n".encode("ascii")
            + stream
            + b"\nendstream"
        ),
    ]

    output = bytearray(b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n")
    offsets = [0]
    for index, obj in enumerate(objects, start=1):
        offsets.append(len(output))
        output.extend(f"{index} 0 obj\n".encode("ascii"))
        output.extend(obj)
        output.extend(b"\nendobj\n")

    xref_offset = len(output)
    output.extend(f"xref\n0 {len(objects) + 1}\n".encode("ascii"))
    output.extend(b"0000000000 65535 f \n")
    for offset in offsets[1:]:
        output.extend(f"{offset:010d} 00000 n \n".encode("ascii"))
    output.extend(
        (
            f"trailer\n<< /Size {len(objects) + 1} /Root 1 0 R >>\n"
            f"startxref\n{xref_offset}\n%%EOF\n"
        ).encode("ascii")
    )

    destination = Path(__file__).with_name("ERD.pdf")
    destination.write_bytes(output)
    print(f"Created {destination}")


if __name__ == "__main__":
    make_pdf()
