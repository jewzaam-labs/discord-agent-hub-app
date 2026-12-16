using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;

namespace DiscordAgentHubApp;

/// <summary>Draws the tray icon: a blue disc, with the unread count on it; red when an agent waits for an answer.</summary>
static class Badge
{
    [DllImport("user32.dll")] static extern bool DestroyIcon(IntPtr h);

    public static Icon Make(int total, int asking)
    {
        using var bmp = new Bitmap(32, 32);
        using (var g = Graphics.FromImage(bmp))
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.TextRenderingHint = System.Drawing.Text.TextRenderingHint.AntiAliasGridFit;
            using var fill = new SolidBrush(asking > 0 ? Color.FromArgb(220, 53, 69) : Color.FromArgb(47, 109, 246));
            g.FillEllipse(fill, 1, 1, 30, 30);
            var text = total <= 0 ? (asking > 0 ? "?" : "") : total > 99 ? "99+" : total.ToString();
            if (text.Length > 0)
            {
                using var font = new Font("Segoe UI", text.Length == 1 ? 17 : text.Length == 2 ? 13 : 10, FontStyle.Bold, GraphicsUnit.Pixel);
                var sf = new StringFormat { Alignment = StringAlignment.Center, LineAlignment = StringAlignment.Center };
                g.DrawString(text, font, Brushes.White, new RectangleF(0, 1, 32, 32), sf);
            }
        }
        var h = bmp.GetHicon();
        try { return (Icon)Icon.FromHandle(h).Clone(); } finally { DestroyIcon(h); }
    }
}
