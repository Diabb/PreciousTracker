// Generated from Alcarin Tengwar Regular v0.83 (SIL Open Font License 1.1).
// Source: https://github.com/Tosche/Alcarin-Tengwar (see third_party/alcarin-tengwar/OFL.txt).
// Shaped offline with HarfBuzz (mark, mkmk, liga, kern) into Y-down Android Canvas coordinates.
@file:Suppress("MagicNumber", "LargeClass", "MaxLineLength")

package com.diabb.precioustracker.shared.design

data class GlyphPlacement(val glyphIndex: Int, val dx: Int, val dy: Int)

data class TengwarCluster(val advance: Int, val glyphs: List<GlyphPlacement>)

data class TengwarInscription(val totalWidth: Int, val clusters: List<TengwarCluster>)

object TengwarVectorInscriptions {
    const val UPEM: Float = 1000.0f
    const val ITALIC_SKEW_X: Float = -0.20f

    val GLYPH_PATHS: List<String> = listOf(
        "M 98 -314V149 C 98 257 97 261 28 291 C 28 296 34 311 37 312 L 140 278 C 177 266 178 262 " +
            "178 219V0H464 C 521 0 568 -22 624 -71 L 625 -74 C 625 -78 619 -90 614 -91 C 587 -76 568 " +
            "-70 490 -70H477 C 530 -110 563 -167 563 -230 C 563 -340 487 -410 385 -410 C 303 -410 230 " +
            "-361 183 -286 L 178 -287V-380 C 178 -406 173 -412 161 -412 C 141 -412 85 -396 37 -372 L " +
            "36 -370 C 36 -364 42 -351 45 -350 C 59 -356 75 -362 85 -362 C 96 -362 98 -355 98 -314 Z " +
            "M 178 -70V-235 C 232 -304 281 -337 350 -337 C 430 -337 485 -285 485 -190 C 485 -134 467 " +
            "-94 434 -70 Z",
        "M 178 307 C 233 307 278 281 318 240 C 318 236 309 223 305 223 C 280 240 253 249 225 249 " +
            "C 172 249 148 223 148 170 C 148 -2 478 -138 478 -316 C 478 -373 450 -414 385 -414 C 338 " +
            "-414 294 -391 263 -362 C 263 -358 272 -343 276 -342 C 296 -358 319 -366 338 -366 C 374 " +
            "-366 398 -344 398 -293 C 398 -211 339 -137 270 -68 C 241 -166 209 -260 181 -323 C 149 " +
            "-395 126 -414 95 -414 C 65 -414 23 -390 -15 -348 C -15 -344 -4 -331 0 -331 C 18 -348 31 " +
            "-355 43 -355 C 60 -355 77 -340 103 -289 C 135 -226 178 -116 210 -9 C 136 62 68 130 68 " +
            "198 C 68 268 104 307 178 307 Z",
        "M 278 -410 C 168 -410 50 -307 50 -170 C 50 -60 126 10 228 10 C 310 10 383 -39 430 -114 L " +
            "435 -113V149 C 435 257 434 261 365 291 C 365 296 371 311 374 312 L 477 278 C 514 266 515 " +
            "262 515 219V-680 C 515 -706 510 -712 498 -712 C 478 -712 422 -696 374 -672 L 373 -670 C " +
            "373 -664 379 -651 382 -650 C 396 -656 412 -662 422 -662 C 433 -662 435 -655 435 " +
            "-614V-165 C 381 -96 332 -63 263 -63 C 183 -63 128 -119 128 -220 C 128 -303 167 -359 215 " +
            "-359 C 247 -359 264 -330 273 -298 C 276 -297 280 -297 283 -297 C 309 -297 344 -313 344 " +
            "-354 C 344 -386 324 -410 278 -410 Z",
        "M 34 -461 247 -619 C 247 -636 206 -673 192 -673 L 20 -480 C 20 -474 29 -461 34 -461 Z",
        "M 103 -314V-126 C 103 -36 102 -32 53 -9 C 53 -4 59 11 62 12 L 145 -17 C 181 -30 183 -33 " +
            "183 -76V-380 C 183 -406 178 -412 166 -412 C 146 -412 90 -396 42 -372 L 41 -370 C 41 -364 " +
            "47 -351 50 -350 C 64 -356 80 -362 90 -362 C 101 -362 103 -355 103 -314 Z",
        "M 36 -462 C 117 -568 144 -609 181 -609 C 207 -609 219 -591 219 -571 C 219 -551 206 -535 " +
            "179 -518 C 179 -511 188 -500 195 -500 C 251 -527 283 -552 283 -598 C 283 -641 256 -673 " +
            "209 -673 C 147 -673 103 -617 20 -480 C 20 -475 32 -462 36 -462 Z",
        "M 210 12 C 353 12 458 -99 458 -207 C 458 -272 427 -321 375 -321 C 341 -321 318 -298 310 " +
            "-273 C 358 -245 384 -210 384 -157 C 384 -83 341 -39 269 -39 C 179 -39 128 -101 128 -192 " +
            "C 128 -298 200 -390 479 -609 C 479 -614 465 -634 460 -635 C 125 -387 50 -305 50 -162 C " +
            "50 -63 106 12 210 12 Z",
        "M 98 -314V149 C 98 257 97 261 28 291 C 28 296 34 311 37 312 L 140 278 C 177 266 178 262 " +
            "178 219V-235 C 232 -304 281 -337 350 -337 C 430 -337 485 -281 485 -180 C 485 -97 446 -41 " +
            "398 -41 C 366 -41 349 -70 340 -102 C 337 -103 333 -103 330 -103 C 304 -103 269 -87 269 " +
            "-46 C 269 -14 289 10 335 10 C 445 10 563 -93 563 -230 C 563 -340 487 -410 385 -410 C 303 " +
            "-410 230 -361 183 -286 L 178 -287V-380 C 178 -406 173 -412 161 -412 C 141 -412 85 -396 " +
            "37 -372 L 36 -370 C 36 -364 42 -351 45 -350 C 59 -356 75 -362 85 -362 C 96 -362 98 -355 " +
            "98 -314 Z",
        "M 135 -330H156 C 103 -290 70 -233 70 -170 C 70 -60 146 10 248 10 C 330 10 403 -39 450 " +
            "-114 L 455 -113V149 C 455 257 454 261 385 291 C 385 296 391 311 394 312 L 497 278 C 534 " +
            "266 535 262 535 219V-274 C 535 -364 536 -368 585 -391 C 585 -396 579 -411 576 -412 C 546 " +
            "-403 517 -400 455 -400H177 C 124 -400 113 -403 99 -412 C 49 -388 30 -371 30 -354 C 30 " +
            "-334 46 -330 135 -330 Z M 455 -330V-165 C 401 -96 352 -63 283 -63 C 203 -63 148 -115 148 " +
            "-210 C 148 -266 166 -306 199 -330 Z",
        "M 159 -573 C 175 -573 209 -607 209 -623 C 209 -639 175 -673 159 -673 C 143 -673 109 -639 " +
            "109 -623 C 109 -607 143 -573 159 -573 Z M 70 -483 C 86 -483 120 -517 120 -533 C 120 -549 " +
            "86 -583 70 -583 C 54 -583 20 -549 20 -533 C 20 -517 54 -483 70 -483 Z M 248 -483 C 264 " +
            "-483 298 -517 298 -533 C 298 -549 264 -583 248 -583 C 232 -583 198 -549 198 -533 C 198 " +
            "-517 232 -483 248 -483 Z",
        "M 103 -314V-126 C 103 -36 102 -32 53 -9 C 53 -4 59 11 62 12 L 145 -17 C 181 -30 183 -33 " +
            "183 -76V-235 C 237 -304 286 -337 355 -337 C 435 -337 490 -281 490 -180 C 490 -97 451 -41 " +
            "403 -41 C 371 -41 354 -70 345 -102 C 342 -103 338 -103 335 -103 C 309 -103 274 -87 274 " +
            "-46 C 274 -14 294 10 340 10 C 450 10 568 -93 568 -230 C 568 -340 492 -410 390 -410 C 308 " +
            "-410 235 -361 188 -286 L 183 -287V-380 C 183 -406 178 -412 166 -412 C 146 -412 90 -396 " +
            "42 -372 L 41 -370 C 41 -364 47 -351 50 -350 C 64 -356 80 -362 90 -362 C 101 -362 103 " +
            "-355 103 -314 Z",
        "M 126 -134 C 147 -134 192 -179 192 -200 C 192 -221 147 -266 126 -266 C 105 -266 60 -221 " +
            "60 -200 C 60 -179 105 -134 126 -134 Z",
        "M 103 -314V-126 C 103 -36 102 -32 53 -9 C 53 -4 59 11 62 12 C 92 3 121 0 183 0H469 C 526 " +
            "0 573 -22 629 -71 L 630 -74 C 630 -78 624 -90 619 -91 C 592 -76 573 -70 495 -70H482 C " +
            "535 -110 568 -167 568 -230 C 568 -340 492 -410 390 -410 C 308 -410 235 -361 188 -286 L " +
            "183 -287V-380 C 183 -406 178 -412 166 -412 C 146 -412 90 -396 42 -372 L 41 -370 C 41 " +
            "-364 47 -351 50 -350 C 64 -356 80 -362 90 -362 C 101 -362 103 -355 103 -314 Z M 183 " +
            "-70V-235 C 237 -304 286 -337 355 -337 C 435 -337 490 -285 490 -190 C 490 -134 472 -94 " +
            "439 -70 Z",
        "M 103 -314V-126 C 103 -36 102 -32 53 -9 C 53 -4 59 11 62 12 L 145 -17 C 181 -30 183 -33 " +
            "183 -76V-235 C 237 -304 286 -337 355 -337 C 435 -337 490 -281 490 -180 C 490 -97 451 -41 " +
            "403 -41 C 371 -41 354 -70 345 -102 C 342 -103 338 -103 335 -103 C 309 -103 274 -87 274 " +
            "-46 C 274 -14 294 10 340 10 C 450 10 568 -93 568 -230 C 568 -241 567 -252 566 -263 C 611 " +
            "-313 655 -337 714 -337 C 794 -337 849 -281 849 -180 C 849 -97 810 -41 762 -41 C 730 -41 " +
            "713 -70 704 -102 C 701 -103 697 -103 694 -103 C 668 -103 633 -87 633 -46 C 633 -14 653 " +
            "10 699 10 C 809 10 927 -93 927 -230 C 927 -340 851 -410 749 -410 C 672 -410 603 -367 556 " +
            "-300 C 531 -369 468 -410 390 -410 C 308 -410 235 -361 188 -286 L 183 -287V-380 C 183 " +
            "-406 178 -412 166 -412 C 146 -412 90 -396 42 -372 L 41 -370 C 41 -364 47 -351 50 -350 C " +
            "64 -356 80 -362 90 -362 C 101 -362 103 -355 103 -314 Z",
        "M 135 -330H156 C 103 -290 70 -233 70 -170 C 70 -60 146 10 248 10 C 325 10 394 -33 441 " +
            "-100 C 466 -31 529 10 607 10 C 689 10 762 -39 809 -114 L 814 -113V-20 C 814 6 819 12 831 " +
            "12 C 851 12 907 -4 955 -28 L 956 -30 C 956 -36 949 -48 946 -49 C 932 -43 917 -38 907 -38 " +
            "C 896 -38 894 -45 894 -86V-274 C 894 -364 895 -368 944 -391 C 944 -396 938 -411 935 -412 " +
            "C 905 -403 876 -400 814 -400H538H535H177 C 124 -400 113 -403 99 -412 C 49 -388 30 -371 " +
            "30 -354 C 30 -334 46 -330 135 -330 Z M 814 -330V-165 C 760 -96 711 -63 642 -63 C 562 -63 " +
            "507 -115 507 -210 C 507 -266 525 -306 558 -330 Z M 148 -210 C 148 -266 166 -306 199 " +
            "-330H515 C 462 -290 429 -233 429 -170 C 429 -159 430 -148 431 -137 C 386 -87 342 -63 283 " +
            "-63 C 203 -63 148 -115 148 -210 Z",
        "M 77 -486 C 95 -486 134 -525 134 -543 C 134 -561 95 -600 77 -600 C 59 -600 20 -561 20 " +
            "-543 C 20 -525 59 -486 77 -486 Z",
        "M 28 -447 C 211 -496 273 -538 273 -607 C 273 -650 247 -676 206 -676 C 173 -676 151 -660 " +
            "120 -617 C 120 -610 128 -600 135 -600 C 147 -612 160 -621 177 -621 C 201 -621 215 -604 " +
            "215 -582 C 215 -549 173 -515 20 -470 C 20 -461 24 -449 28 -447 Z",
        "M 98 -314V149 C 98 257 97 261 28 291 C 28 296 34 311 37 312 L 140 278 C 177 266 178 262 " +
            "178 219V-380 C 178 -406 173 -412 161 -412 C 141 -412 85 -396 37 -372 L 36 -370 C 36 -364 " +
            "42 -351 45 -350 C 59 -356 75 -362 85 -362 C 96 -362 98 -355 98 -314 Z",
        "M 90 -614V-126 C 90 -36 89 -32 40 -9 C 40 -4 46 11 49 12 L 132 -17 C 168 -30 170 -33 170 " +
            "-76V-235 C 224 -304 273 -337 342 -337 C 422 -337 477 -281 477 -180 C 477 -97 438 -41 390 " +
            "-41 C 358 -41 341 -70 332 -102 C 329 -103 325 -103 322 -103 C 296 -103 261 -87 261 -46 C " +
            "261 -14 281 10 327 10 C 437 10 555 -93 555 -230 C 555 -241 554 -252 553 -263 C 598 -313 " +
            "642 -337 701 -337 C 781 -337 836 -281 836 -180 C 836 -97 797 -41 749 -41 C 717 -41 700 " +
            "-70 691 -102 C 688 -103 684 -103 681 -103 C 655 -103 620 -87 620 -46 C 620 -14 640 10 " +
            "686 10 C 796 10 914 -93 914 -230 C 914 -340 838 -410 736 -410 C 659 -410 590 -367 543 " +
            "-300 C 518 -369 455 -410 377 -410 C 295 -410 222 -361 175 -286 L 170 -287V-680 C 170 " +
            "-706 165 -712 153 -712 C 133 -712 77 -696 29 -672 L 28 -670 C 28 -664 34 -651 37 -650 C " +
            "51 -656 67 -662 77 -662 C 88 -662 90 -655 90 -614 Z",
        "M 103 -314V-126 C 103 -36 102 -32 53 -9 C 53 -4 59 11 62 12 C 92 3 121 0 183 " +
            "0H459H462H828 C 885 0 932 -22 988 -71 L 989 -74 C 989 -78 983 -90 978 -91 C 951 -76 932 " +
            "-70 854 -70H841 C 894 -110 927 -167 927 -230 C 927 -340 851 -410 749 -410 C 672 -410 603 " +
            "-367 556 -300 C 531 -369 468 -410 390 -410 C 308 -410 235 -361 188 -286 L 183 -287V-380 " +
            "C 183 -406 178 -412 166 -412 C 146 -412 90 -396 42 -372 L 41 -370 C 41 -364 47 -351 50 " +
            "-350 C 64 -356 80 -362 90 -362 C 101 -362 103 -355 103 -314 Z M 183 -70V-235 C 237 -304 " +
            "286 -337 355 -337 C 435 -337 490 -285 490 -190 C 490 -134 472 -94 439 -70 Z M 482 -70 C " +
            "535 -110 568 -167 568 -230 C 568 -241 567 -252 566 -263 C 611 -313 655 -337 714 -337 C " +
            "794 -337 849 -285 849 -190 C 849 -134 831 -94 798 -70 Z",
        "M 98 -314V149 C 98 257 97 261 28 291 C 28 296 34 311 37 312 L 140 278 C 177 266 178 262 " +
            "178 219V-235 C 232 -304 281 -337 350 -337 C 430 -337 485 -281 485 -180 C 485 -97 446 -41 " +
            "398 -41 C 366 -41 349 -70 340 -102 C 337 -103 333 -103 330 -103 C 304 -103 269 -87 269 " +
            "-46 C 269 -14 289 10 335 10 C 445 10 563 -93 563 -230 C 563 -241 562 -252 561 -263 C 606 " +
            "-313 650 -337 709 -337 C 789 -337 844 -281 844 -180 C 844 -97 805 -41 757 -41 C 725 -41 " +
            "708 -70 699 -102 C 696 -103 692 -103 689 -103 C 663 -103 628 -87 628 -46 C 628 -14 648 " +
            "10 694 10 C 804 10 922 -93 922 -230 C 922 -340 846 -410 744 -410 C 667 -410 598 -367 551 " +
            "-300 C 526 -369 463 -410 385 -410 C 303 -410 230 -361 183 -286 L 178 -287V-380 C 178 " +
            "-406 173 -412 161 -412 C 141 -412 85 -396 37 -372 L 36 -370 C 36 -364 42 -351 45 -350 C " +
            "59 -356 75 -362 85 -362 C 96 -362 98 -355 98 -314 Z",
        "M 440 12 C 471 12 510 -10 549 -50 C 549 -55 538 -69 534 -69 C 513 -52 499 -46 485 -46 C " +
            "470 -46 459 -55 435 -100 C 399 -165 365 -261 338 -321 C 306 -393 287 -412 251 -412 C 219 " +
            "-412 176 -386 136 -339 C 136 -335 147 -322 151 -322 C 174 -344 191 -353 207 -353 C 223 " +
            "-353 238 -337 265 -284 C 266 -283 267 -281 267 -279 C 233 -219 203 -171 176 -134 C 155 " +
            "-105 132 -94 110 -94 C 95 -94 78 -103 60 -119 C 33 -102 15 -75 15 -49 C 15 -10 37 12 70 " +
            "12 C 108 12 139 -7 181 -72 C 213 -122 250 -187 282 -248 C 305 -198 336 -123 357 -79 C " +
            "391 -8 409 12 440 12 Z",
        "M 288 185 C 471 185 615 44 615 -70 C 615 -125 592 -150 554 -150 C 527 -150 502 -133 492 " +
            "-113 C 522 -84 534 -59 534 -24 C 534 66 462 136 338 136 C 213 136 129 54 129 -70 C 129 " +
            "-172 186 -253 328 -330H466 C 523 -330 570 -352 626 -401 L 627 -404 C 627 -408 621 -420 " +
            "616 -421 C 589 -406 570 -400 492 -400H201 C 144 -400 97 -378 41 -329 L 40 -326 C 40 -322 " +
            "46 -310 51 -309 C 78 -324 97 -330 175 -330H263V-326 C 119 -253 51 -163 51 -42 C 51 87 " +
            "137 185 288 185 Z",
        "M 222 10 C 350 10 470 -93 470 -234 C 470 -333 410 -410 298 -410 C 170 -410 50 -308 50 " +
            "-166 C 50 -67 110 10 222 10 Z M 274 -37 C 187 -37 125 -109 125 -217 C 125 -311 172 -363 " +
            "246 -363 C 333 -363 395 -290 395 -183 C 395 -89 348 -37 274 -37 Z",
        "M 98 -314V149 C 98 257 97 261 28 291 C 28 296 34 311 37 312 L 140 278 C 177 266 178 262 " +
            "178 219V0H454H457H823 C 880 0 927 -22 983 -71 L 984 -74 C 984 -78 978 -90 973 -91 C 946 " +
            "-76 927 -70 849 -70H836 C 889 -110 922 -167 922 -230 C 922 -340 846 -410 744 -410 C 667 " +
            "-410 598 -367 551 -300 C 526 -369 463 -410 385 -410 C 303 -410 230 -361 183 -286 L 178 " +
            "-287V-380 C 178 -406 173 -412 161 -412 C 141 -412 85 -396 37 -372 L 36 -370 C 36 -364 42 " +
            "-351 45 -350 C 59 -356 75 -362 85 -362 C 96 -362 98 -355 98 -314 Z M 178 -70V-235 C 232 " +
            "-304 281 -337 350 -337 C 430 -337 485 -285 485 -190 C 485 -134 467 -94 434 -70 Z M 477 " +
            "-70 C 530 -110 563 -167 563 -230 C 563 -241 562 -252 561 -263 C 606 -313 650 -337 709 " +
            "-337 C 789 -337 844 -285 844 -190 C 844 -134 826 -94 793 -70 Z",
        "M 90 -614V-126 C 90 -36 89 -32 40 -9 C 40 -4 46 11 49 12 C 79 3 108 0 170 0H456 C 513 0 " +
            "560 -22 616 -71 L 617 -74 C 617 -78 611 -90 606 -91 C 579 -76 560 -70 482 -70H469 C 522 " +
            "-110 555 -167 555 -230 C 555 -340 479 -410 377 -410 C 295 -410 222 -361 175 -286 L 170 " +
            "-287V-680 C 170 -706 165 -712 153 -712 C 133 -712 77 -696 29 -672 L 28 -670 C 28 -664 34 " +
            "-651 37 -650 C 51 -656 67 -662 77 -662 C 88 -662 90 -655 90 -614 Z M 170 -70V-235 C 224 " +
            "-304 273 -337 342 -337 C 422 -337 477 -285 477 -190 C 477 -134 459 -94 426 -70 Z",
        "M 444 12 C 475 12 514 -10 553 -50 C 553 -55 542 -69 538 -69 C 517 -52 503 -46 489 -46 C " +
            "472 -46 457 -60 418 -141 C 355 -273 276 -512 228 -621 C 196 -693 177 -712 141 -712 C 110 " +
            "-712 67 -685 28 -637 C 28 -633 39 -620 43 -620 C 65 -643 82 -653 97 -653 C 113 -653 130 " +
            "-637 155 -584 C 189 -512 229 -408 270 -303 C 233 -232 200 -176 172 -134 C 152 -106 131 " +
            "-94 110 -94 C 95 -94 78 -103 60 -119 C 33 -102 15 -75 15 -49 C 15 -10 37 12 70 12 C 107 " +
            "12 137 -6 177 -73 C 210 -128 251 -203 284 -269 C 310 -202 337 -136 362 -79 C 394 -7 413 " +
            "12 444 12 Z",
    )

    // "PreciousTracker · One Ring to keep them warm, and in the daily routine bind them"
    val ONE_RING: TengwarInscription = TengwarInscription(
        totalWidth = 32216,
        clusters = listOf(
            TengwarCluster(advance = 615, glyphs = listOf(GlyphPlacement(0, 0, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(1, 0, 0))),
            TengwarCluster(advance = 595, glyphs = listOf(GlyphPlacement(2, 0, 0), GlyphPlacement(3, 120, 0))),
            TengwarCluster(advance = 263, glyphs = listOf(GlyphPlacement(4, 0, 0), GlyphPlacement(5, 0, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(6, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(1, 0, 0))),
            TengwarCluster(advance = 625, glyphs = listOf(GlyphPlacement(8, 0, 0), GlyphPlacement(9, 164, 0))),
            TengwarCluster(advance = 618, glyphs = listOf(GlyphPlacement(10, 0, 0), GlyphPlacement(3, 187, 0))),
            TengwarCluster(advance = 252, glyphs = listOf(GlyphPlacement(11, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 640, glyphs = listOf(GlyphPlacement(12, 0, 0))),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0), GlyphPlacement(5, 355, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(1, 0, 0))),
            TengwarCluster(advance = 997, glyphs = listOf(GlyphPlacement(14, 0, 0), GlyphPlacement(15, 433, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 263, glyphs = listOf(GlyphPlacement(4, 0, 0), GlyphPlacement(16, 3, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 625, glyphs = listOf(GlyphPlacement(8, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(3, 15, 0))),
            TengwarCluster(advance = 635, glyphs = listOf(GlyphPlacement(0, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 964, glyphs = listOf(GlyphPlacement(18, 0, 0))),
            TengwarCluster(advance = 999, glyphs = listOf(GlyphPlacement(19, 0, 0), GlyphPlacement(3, 375, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 640, glyphs = listOf(GlyphPlacement(12, 0, 0))),
            TengwarCluster(advance = 618, glyphs = listOf(GlyphPlacement(10, 0, 0), GlyphPlacement(9, 141, 0))),
            TengwarCluster(advance = 999, glyphs = listOf(GlyphPlacement(19, 0, 0))),
            TengwarCluster(advance = 252, glyphs = listOf(GlyphPlacement(11, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0), GlyphPlacement(9, 321, 0))),
            TengwarCluster(advance = 972, glyphs = listOf(GlyphPlacement(20, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0), GlyphPlacement(15, 403, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 964, glyphs = listOf(GlyphPlacement(18, 0, 0))),
            TengwarCluster(advance = 263, glyphs = listOf(GlyphPlacement(4, 0, 0), GlyphPlacement(3, 12, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 942, glyphs = listOf(GlyphPlacement(20, 0, 0))),
            TengwarCluster(advance = 543, glyphs = listOf(GlyphPlacement(21, 0, 0), GlyphPlacement(9, 123, 0))),
            TengwarCluster(advance = 640, glyphs = listOf(GlyphPlacement(22, 0, 0))),
            TengwarCluster(advance = 263, glyphs = listOf(GlyphPlacement(4, 0, 0), GlyphPlacement(15, 48, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(1, 0, 0))),
            TengwarCluster(advance = 520, glyphs = listOf(GlyphPlacement(23, 0, 0), GlyphPlacement(16, 138, 0))),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(15, 51, 0))),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 994, glyphs = listOf(GlyphPlacement(24, 0, 0))),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0), GlyphPlacement(15, 403, 0))),
            TengwarCluster(advance = 972, glyphs = listOf(GlyphPlacement(20, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 964, glyphs = listOf(GlyphPlacement(18, 0, 0))),
            TengwarCluster(advance = 999, glyphs = listOf(GlyphPlacement(19, 0, 0), GlyphPlacement(3, 375, 0))),
        ),
    )

    // "Neither too long nor too brief, the Ring keeps its appointed hour." (repeated twice)
    val RANGE_DIAL_DOUBLED: TengwarInscription = TengwarInscription(
        totalWidth = 49242,
        clusters = listOf(
            TengwarCluster(advance = 947, glyphs = listOf(GlyphPlacement(13, 0, 0))),
            TengwarCluster(advance = 543, glyphs = listOf(GlyphPlacement(21, 0, 0), GlyphPlacement(3, 169, 0))),
            TengwarCluster(advance = 964, glyphs = listOf(GlyphPlacement(18, 0, 0))),
            TengwarCluster(advance = 618, glyphs = listOf(GlyphPlacement(10, 0, 0), GlyphPlacement(3, 187, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(16, 6, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 640, glyphs = listOf(GlyphPlacement(22, 0, 0))),
            TengwarCluster(advance = 997, glyphs = listOf(GlyphPlacement(14, 0, 0), GlyphPlacement(5, 385, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0))),
            TengwarCluster(advance = 618, glyphs = listOf(GlyphPlacement(10, 0, 0), GlyphPlacement(5, 175, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(16, 6, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 974, glyphs = listOf(GlyphPlacement(24, 0, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(1, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(15, 51, 0))),
            TengwarCluster(advance = 627, glyphs = listOf(GlyphPlacement(25, 0, 0))),
            TengwarCluster(advance = 252, glyphs = listOf(GlyphPlacement(11, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 964, glyphs = listOf(GlyphPlacement(18, 0, 0))),
            TengwarCluster(advance = 263, glyphs = listOf(GlyphPlacement(4, 0, 0), GlyphPlacement(3, 12, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(1, 0, 0))),
            TengwarCluster(advance = 997, glyphs = listOf(GlyphPlacement(14, 0, 0), GlyphPlacement(15, 433, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 625, glyphs = listOf(GlyphPlacement(8, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(3, 15, 0))),
            TengwarCluster(advance = 635, glyphs = listOf(GlyphPlacement(0, 0, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(6, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0), GlyphPlacement(15, 226, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(6, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 655, glyphs = listOf(GlyphPlacement(0, 0, 0), GlyphPlacement(9, 152, 0))),
            TengwarCluster(advance = 543, glyphs = listOf(GlyphPlacement(21, 0, 0), GlyphPlacement(5, 157, 0))),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0))),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 972, glyphs = listOf(GlyphPlacement(20, 0, 0), GlyphPlacement(3, 369, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 527, glyphs = listOf(GlyphPlacement(26, 0, 0))),
            TengwarCluster(advance = 520, glyphs = listOf(GlyphPlacement(23, 0, 0), GlyphPlacement(5, 135, 0))),
            TengwarCluster(advance = 618, glyphs = listOf(GlyphPlacement(10, 0, 0))),
            TengwarCluster(advance = 252, glyphs = listOf(GlyphPlacement(11, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 947, glyphs = listOf(GlyphPlacement(13, 0, 0))),
            TengwarCluster(advance = 543, glyphs = listOf(GlyphPlacement(21, 0, 0), GlyphPlacement(3, 169, 0))),
            TengwarCluster(advance = 964, glyphs = listOf(GlyphPlacement(18, 0, 0))),
            TengwarCluster(advance = 618, glyphs = listOf(GlyphPlacement(10, 0, 0), GlyphPlacement(3, 187, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(16, 6, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 640, glyphs = listOf(GlyphPlacement(22, 0, 0))),
            TengwarCluster(advance = 997, glyphs = listOf(GlyphPlacement(14, 0, 0), GlyphPlacement(5, 385, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0))),
            TengwarCluster(advance = 618, glyphs = listOf(GlyphPlacement(10, 0, 0), GlyphPlacement(5, 175, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(16, 6, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 974, glyphs = listOf(GlyphPlacement(24, 0, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(1, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(15, 51, 0))),
            TengwarCluster(advance = 627, glyphs = listOf(GlyphPlacement(25, 0, 0))),
            TengwarCluster(advance = 252, glyphs = listOf(GlyphPlacement(11, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 964, glyphs = listOf(GlyphPlacement(18, 0, 0))),
            TengwarCluster(advance = 263, glyphs = listOf(GlyphPlacement(4, 0, 0), GlyphPlacement(3, 12, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(1, 0, 0))),
            TengwarCluster(advance = 997, glyphs = listOf(GlyphPlacement(14, 0, 0), GlyphPlacement(15, 433, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 625, glyphs = listOf(GlyphPlacement(8, 0, 0))),
            TengwarCluster(advance = 258, glyphs = listOf(GlyphPlacement(17, 0, 0), GlyphPlacement(3, 15, 0))),
            TengwarCluster(advance = 635, glyphs = listOf(GlyphPlacement(0, 0, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(6, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0), GlyphPlacement(15, 226, 0))),
            TengwarCluster(advance = 508, glyphs = listOf(GlyphPlacement(6, 0, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 655, glyphs = listOf(GlyphPlacement(0, 0, 0), GlyphPlacement(9, 152, 0))),
            TengwarCluster(advance = 543, glyphs = listOf(GlyphPlacement(21, 0, 0), GlyphPlacement(5, 157, 0))),
            TengwarCluster(advance = 977, glyphs = listOf(GlyphPlacement(13, 0, 0))),
            TengwarCluster(advance = 613, glyphs = listOf(GlyphPlacement(7, 0, 0))),
            TengwarCluster(advance = 972, glyphs = listOf(GlyphPlacement(20, 0, 0), GlyphPlacement(3, 369, 0))),
            TengwarCluster(advance = 200, glyphs = emptyList()),
            TengwarCluster(advance = 527, glyphs = listOf(GlyphPlacement(26, 0, 0))),
            TengwarCluster(advance = 520, glyphs = listOf(GlyphPlacement(23, 0, 0), GlyphPlacement(5, 135, 0))),
            TengwarCluster(advance = 618, glyphs = listOf(GlyphPlacement(10, 0, 0))),
            TengwarCluster(advance = 252, glyphs = listOf(GlyphPlacement(11, 0, 0))),
        ),
    )
}
