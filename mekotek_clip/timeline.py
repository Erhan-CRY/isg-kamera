# Shared timeline: 126 BPM, segments aligned to bars
BPM = 126.0
BEAT = 60.0 / BPM          # 0.47619 s
BAR = 4 * BEAT             # 1.90476 s

S1 = 0.0
S1_END = 3 * BAR           # 5.714  intro / title
S2 = S1_END
S2_END = S2 + 5 * BAR      # 15.238 team intro
S3 = S2_END
S3_END = S3 + 15 * BAR     # 43.810 sales montage
S4 = S3_END
S4_END = S4 + 7 * BAR      # 57.143 halay
S5 = S4_END
S5_END = S5 + 5 * BAR      # 66.667 trophy ceremony
S6 = S5_END
S6_END = S6 + 3 * BAR      # 72.381 end card
TOTAL = S6_END

# sale/contract flash moments (every 2 bars inside S3)
SALES = [S3 + k * 2 * BAR for k in range(1, 8)]

FPS = 24
W, H = 1080, 1920