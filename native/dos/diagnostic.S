/* SPDX-License-Identifier: GPL-2.0-or-later
 * Original DOS COM diagnostic. VGA blue + PC speaker, then green and
 * silent on a key press. Escape returns to DOS.
 */
.code16
.global _start
_start:
    mov $0x13, %ax
    int $0x10
    mov $0xa000, %ax
    mov %ax, %es
    mov $1, %al
    call fill

    mov $0xb6, %al
    out %al, $0x43
    mov $2712, %ax
    out %al, $0x42
    mov %ah, %al
    out %al, $0x42
    in $0x61, %al
    or $3, %al
    out %al, $0x61

wait_key:
    xor %ax, %ax
    int $0x16
    cmp $0x1b, %al
    je quit
    call silence
    mov $2, %al
    call fill
    jmp wait_key

quit:
    call silence
    mov $0x0003, %ax
    int $0x10
    mov $0x4c00, %ax
    int $0x21

fill:
    cld
    xor %di, %di
    mov $64000, %cx
    rep stosb
    ret

silence:
    in $0x61, %al
    and $0xfc, %al
    out %al, $0x61
    ret
