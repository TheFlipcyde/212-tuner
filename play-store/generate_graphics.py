#!/usr/bin/env python3
"""Generate Play Store icon, feature graphic, and phone screenshots for 212 Tuner."""

from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent
SHOTS = ROOT / "screenshots"
SHOTS.mkdir(exist_ok=True)

BG = (11, 15, 20)
SURFACE = (21, 28, 36)
AMBER = (255, 176, 32)
MINT = (61, 220, 151)
DANGER = (255, 90, 90)
MUTED = (154, 168, 181)
TEXT = (244, 247, 250)
NAV = (21, 28, 36)

FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FONT_B = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def font(size, bold=False):
    return ImageFont.truetype(FONT_B if bold else FONT, size)


def rounded(draw, box, fill, radius=24):
    draw.rounded_rectangle(box, radius=radius, fill=fill)


def phone_chrome(title_tab):
    img = Image.new("RGB", (1080, 1920), BG)
    draw = ImageDraw.Draw(img)
    draw.rectangle((0, 0, 1080, 72), fill=(8, 10, 14))
    draw.text((40, 22), "9:41", font=font(28, True), fill=TEXT)
    draw.text((860, 22), "100%", font=font(28), fill=MUTED)
    draw.rectangle((0, 1760, 1080, 1920), fill=NAV)
    tabs = [("Live", 90), ("Tune", 280), ("Cam", 490), ("Log", 700), ("Setup", 900)]
    for name, x in tabs:
        color = AMBER if name == title_tab else MUTED
        draw.text((x, 1828), name, font=font(28, name == title_tab), fill=color)
    return img, draw


def save_shot(img, name):
    path = SHOTS / name
    img.save(path, "PNG")
    return path


def shot_live():
    img, draw = phone_chrome("Live")
    draw.text((360, 110), "212 TUNER", font=font(42, True), fill=AMBER)
    draw.text((250, 170), "For Predator 212 and clone engines", font=font(28), fill=MUTED)
    draw.text((330, 220), "4-stroke  ·  RPM = Hz × 120", font=font(28), fill=MUTED)
    draw.text((300, 300), "1812", font=font(180, True), fill=AMBER)
    draw.text((470, 500), "RPM", font=font(40), fill=MUTED)
    draw.text((360, 560), "15.1 Hz firing", font=font(32), fill=MUTED)
    rounded(draw, (48, 640, 1032, 860), SURFACE, 28)
    draw.text((80, 670), "Stability  91   Steady", font=font(40, True), fill=MINT)
    draw.text((80, 740), "Warm idle is even and holds near 1800 RPM.", font=font(28), fill=MUTED)
    draw.text((80, 790), "Lean: hunting or stumble.  Rich: lope or smoke.", font=font(26), fill=MUTED)
    rounded(draw, (48, 900, 1032, 1280), SURFACE, 28)
    points = []
    for i in range(40):
        x = 80 + i * 23
        y = 1100 + int(18 * ((i % 7) - 3))
        points.append((x, y))
    draw.line(points, fill=AMBER, width=6)
    draw.text((80, 1320), "Hold 30–50 cm from the muffler. Wear hearing protection.", font=font(26), fill=MUTED)
    rounded(draw, (48, 1580, 700, 1700), AMBER, 28)
    draw.text((250, 1610), "STOP", font=font(44, True), fill=(26, 18, 4))
    rounded(draw, (730, 1580, 1032, 1700), SURFACE, 28)
    draw.text((820, 1615), "Log", font=font(40, True), fill=TEXT)
    return save_shot(img, "01-live-rpm.png")


def shot_tune():
    img, draw = phone_chrome("Tune")
    draw.text((48, 110), "Guided carb tune", font=font(48, True), fill=AMBER)
    draw.text((48, 180), "Step 6 of 10", font=font(30), fill=MUTED)
    draw.text((48, 240), "Sweep the idle mixture screw", font=font(40, True), fill=TEXT)
    body = (
        "Turn the idle mixture screw in 1/8-turn steps using the learned "
        "direction. After each step wait for RPM to settle, then record 5 seconds. "
        "Look for the highest, steadiest idle."
    )
    y = 320
    for line in wrap(body, 42):
        draw.text((48, y), line, font=font(30), fill=TEXT)
        y += 44
    draw.text((48, 560), "Live: 1768 RPM    stability 84 Steady", font=font(32, True), fill=AMBER)
    rounded(draw, (48, 640, 1032, 760), SURFACE, 24)
    draw.text((80, 675), "Recorded 1/8 turn  ·  1810 RPM  ·  88", font=font(30), fill=MINT)
    rounded(draw, (48, 800, 1032, 920), SURFACE, 24)
    draw.text((80, 835), "Recorded 1/4 turn  ·  1768 RPM  ·  84", font=font(30), fill=TEXT)
    rounded(draw, (48, 1500, 1032, 1640), AMBER, 28)
    draw.text((300, 1540), "Record 5 seconds", font=font(40, True), fill=(26, 18, 4))
    return save_shot(img, "02-tune-wizard.png")


def shot_camera():
    img, draw = phone_chrome("Cam")
    draw.rectangle((0, 72, 1080, 1500), fill=(28, 32, 28))
    draw.ellipse((180, 280, 900, 1100), outline=(90, 96, 88), width=10)
    draw.ellipse((430, 520, 650, 740), outline=AMBER, width=8)
    draw.ellipse((250, 860, 430, 1040), outline=MINT, width=8)
    draw.ellipse((700, 900, 880, 1080), outline=(120, 170, 220), width=8)
    draw.text((455, 470), "Idle  1/8 CW", font=font(28, True), fill=AMBER)
    draw.text((230, 820), "Mixture", font=font(28, True), fill=MINT)
    draw.text((730, 860), "Bowl", font=font(28, True), fill=(120, 170, 220))
    rounded(draw, (48, 1520, 1032, 1720), SURFACE, 24)
    draw.text((80, 1550), "1810 RPM    stability 90 Steady", font=font(32, True), fill=AMBER)
    draw.text((80, 1610), "Turn idle speed clockwise 1/8 to raise RPM.", font=font(28), fill=TEXT)
    return save_shot(img, "03-camera-guide.png")


def shot_setup():
    img, draw = phone_chrome("Setup")
    draw.text((48, 110), "Setup", font=font(52, True), fill=AMBER)
    draw.text((48, 180), "212 Tuner  ·  for Predator 212 and clone engines", font=font(26), fill=MUTED)
    draw.text((48, 250), "Carb profile", font=font(34, True), fill=TEXT)
    rows = [
        "Mixture screw: Unknown  ·  learned CW leans",
        "Main jet: #36 clone",
        "Pilot jet: #35",
        "Mods: exhaust",
        "Altitude: 4200 ft",
    ]
    y = 320
    for row in rows:
        rounded(draw, (48, y, 1032, y + 90), SURFACE, 20)
        draw.text((80, y + 26), row, font=font(30), fill=TEXT)
        y += 110
    draw.text((48, 900), "Help", font=font(34, True), fill=TEXT)
    help_text = "Report a bug or send feedback opens your email app. Nothing is uploaded until you send the message."
    y = 960
    for line in wrap(help_text, 44):
        draw.text((48, y), line, font=font(28), fill=MUTED)
        y += 40
    rounded(draw, (48, 1100, 1032, 1240), AMBER, 28)
    draw.text((180, 1140), "Report a bug / Send feedback", font=font(36, True), fill=(26, 18, 4))
    return save_shot(img, "04-setup-feedback.png")


def shot_feedback():
    img, draw = phone_chrome("Setup")
    draw.text((48, 110), "Report a bug / Send feedback", font=font(40, True), fill=AMBER)
    note = "This opens your email app. Nothing is uploaded automatically. Review the draft, then send it yourself."
    y = 180
    for line in wrap(note, 46):
        draw.text((48, y), line, font=font(28), fill=MUTED)
        y += 40
    rounded(draw, (48, 300, 1032, 520), SURFACE, 20)
    draw.text((72, 320), "What happened?", font=font(26), fill=MUTED)
    draw.text((72, 370), "Idle RPM jumped to 3600 after one click.", font=font(30), fill=TEXT)
    rounded(draw, (48, 550, 1032, 770), SURFACE, 20)
    draw.text((72, 570), "What did you expect?", font=font(26), fill=MUTED)
    draw.text((72, 620), "Stay near 1800 and stay steady.", font=font(30), fill=TEXT)
    rounded(draw, (48, 810, 1032, 920), SURFACE, 20)
    draw.text((72, 845), "Attach a screenshot (optional)", font=font(30), fill=TEXT)
    rounded(draw, (48, 1500, 1032, 1640), AMBER, 28)
    draw.text((330, 1540), "Open email app", font=font(40, True), fill=(26, 18, 4))
    return save_shot(img, "05-feedback-form.png")


def wrap(text, width):
    words = text.split()
    lines, current = [], ""
    for word in words:
        trial = f"{current} {word}".strip()
        if len(trial) <= width:
            current = trial
        else:
            lines.append(current)
            current = word
    if current:
        lines.append(current)
    return lines


def icon_512():
    img = Image.new("RGB", (512, 512), BG)
    draw = ImageDraw.Draw(img)
    draw.ellipse((56, 56, 456, 456), outline=AMBER, width=28)
    draw.polygon([(256, 256), (360, 170), (280, 280)], fill=AMBER)
    draw.ellipse((236, 236, 276, 276), fill=MINT)
    draw.rectangle((150, 390, 200, 412), fill=TEXT)
    draw.rectangle((230, 390, 280, 412), fill=TEXT)
    draw.rectangle((310, 390, 360, 412), fill=TEXT)
    img.save(ROOT / "icon-512.png", "PNG")


def feature():
    img = Image.new("RGB", (1024, 500), BG)
    draw = ImageDraw.Draw(img)
    draw.ellipse((40, 70, 360, 390), outline=AMBER, width=18)
    draw.polygon([(200, 230), (290, 150), (220, 250)], fill=AMBER)
    draw.ellipse((184, 214, 216, 246), fill=MINT)
    draw.text((400, 140), "212 Tuner", font=font(72, True), fill=AMBER)
    draw.text((400, 240), "RPM, stability, and a guided carb tune", font=font(28), fill=TEXT)
    draw.text((400, 300), "For Predator 212 and clone engines", font=font(26), fill=MUTED)
    img.save(ROOT / "feature-graphic-1024x500.png", "PNG")


if __name__ == "__main__":
    shot_live()
    shot_tune()
    shot_camera()
    shot_setup()
    shot_feedback()
    icon_512()
    feature()
    print("wrote Play graphics")
