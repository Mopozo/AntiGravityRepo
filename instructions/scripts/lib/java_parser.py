"""Character-level Java 25 declaration scanner (zero external dependencies)."""
from __future__ import annotations

import re
from dataclasses import dataclass, field
from pathlib import Path

CONTROL_KEYWORDS = {
    "if",
    "for",
    "while",
    "switch",
    "try",
    "catch",
    "finally",
    "synchronized",
    "else",
    "do",
    "return",
    "throw",
    "yield",
    "assert",
    "case",
    "default",
}

MODIFIER_WORDS = {
    "public",
    "protected",
    "private",
    "static",
    "final",
    "abstract",
    "synchronized",
    "native",
    "strictfp",
    "transient",
    "volatile",
    "default",
    "sealed",
    "non-sealed",
}

TYPE_KIND_RE = re.compile(r"\b(class|interface|enum|record)\s+([A-Za-z_][A-Za-z0-9_]*)")
AT_INTERFACE_RE = re.compile(r"@interface\s+([A-Za-z_][A-Za-z0-9_]*)")
PACKAGE_RE = re.compile(r"^\s*package\s+([A-Za-z0-9_.]+)\s*;", re.MULTILINE)
IDENT_RE = re.compile(r"[A-Za-z_][A-Za-z0-9_]*")
WS_RE = re.compile(r"\s+")


@dataclass
class JavaMember:
    kind: str  # "type" | "ctor" | "method" | "field" | "enum_const"
    name: str
    signature: str
    modifiers: list[str] = field(default_factory=list)
    start_line: int = 1
    end_line: int = 1
    owner: str = ""
    annot_start_line: int = 1

    @property
    def is_public_or_protected(self) -> bool:
        return "public" in self.modifiers or "protected" in self.modifiers


@dataclass
class JavaFileSummary:
    path: Path
    package: str
    line_count: int
    members: list[JavaMember] = field(default_factory=list)


@dataclass
class _ActiveType:
    name: str
    kind: str  # "class" | "interface" | "enum" | "record" | "@interface"
    body_depth: int
    member: JavaMember
    enum_constants_done: bool = False


@dataclass
class _OpenBlock:
    depth_after_open: int
    member: JavaMember | None
    active_type: _ActiveType | None = None


def _strip_comments_and_strings(source: str) -> str:
    """Replace comments and string/char literal bodies with spaces, preserving newlines."""
    out: list[str] = []
    n = len(source)
    i = 0
    while i < n:
        ch = source[i]
        nxt = source[i + 1] if i + 1 < n else ""
        # Line comment
        if ch == "/" and nxt == "/":
            i += 2
            while i < n and source[i] != "\n":
                i += 1
            continue
        # Block comment
        if ch == "/" and nxt == "*":
            i += 2
            while i < n:
                if source[i] == "\n":
                    out.append("\n")
                if source[i] == "*" and i + 1 < n and source[i + 1] == "/":
                    i += 2
                    break
                i += 1
            continue
        # Text block """..."""
        if ch == '"' and source[i : i + 3] == '"""':
            out.append('""')
            i += 3
            while i < n:
                if source[i] == "\\" and i + 1 < n:
                    if source[i + 1] == "\n":
                        out.append("\n")
                    i += 2
                    continue
                if source[i] == "\n":
                    out.append("\n")
                    i += 1
                    continue
                if source[i : i + 3] == '"""':
                    i += 3
                    break
                i += 1
            continue
        # String literal
        if ch == '"':
            out.append('""')
            i += 1
            while i < n:
                if source[i] == "\\" and i + 1 < n:
                    if source[i + 1] == "\n":
                        out.append("\n")
                    i += 2
                    continue
                if source[i] == "\n":
                    out.append("\n")
                    i += 1
                    break
                if source[i] == '"':
                    i += 1
                    break
                i += 1
            continue
        # Char literal
        if ch == "'":
            out.append("''")
            i += 1
            while i < n:
                if source[i] == "\\" and i + 1 < n:
                    i += 2
                    continue
                if source[i] == "\n":
                    out.append("\n")
                    i += 1
                    break
                if source[i] == "'":
                    i += 1
                    break
                i += 1
            continue
        out.append(ch)
        i += 1
    return "".join(out)


def _collapse_ws(text: str) -> str:
    return WS_RE.sub(" ", text).strip()


def _strip_leading_annotations(text: str) -> str:
    """Strip leading Java annotations like @Override or @SuppressWarnings(...) while keeping @interface."""
    s = text.lstrip()
    i = 0
    n = len(s)
    while i < n and s[i] == "@":
        if s[i:].startswith("@interface"):
            break
        i += 1
        while i < n and (s[i].isalnum() or s[i] in "_."):
            i += 1
        while i < n and s[i].isspace():
            i += 1
        if i < n and s[i] == "(":
            depth = 1
            i += 1
            while i < n and depth > 0:
                if s[i] == "(":
                    depth += 1
                elif s[i] == ")":
                    depth -= 1
                i += 1
        while i < n and s[i].isspace():
            i += 1
    return s[i:].strip()


def _extract_modifiers(header: str) -> list[str]:
    mods: list[str] = []
    for tok in header.split():
        if tok in MODIFIER_WORDS:
            mods.append(tok)
        elif tok.startswith("@"):
            continue
        else:
            break
    return mods


def _find_top_level_char(text: str, target: str) -> int:
    paren = 0
    angle = 0
    bracket = 0
    for i, ch in enumerate(text):
        if ch == target and paren == 0 and angle == 0 and bracket == 0:
            return i
        if ch == "(":
            paren += 1
        elif ch == ")" and paren > 0:
            paren -= 1
        elif ch == "<":
            angle += 1
        elif ch == ">" and angle > 0:
            angle -= 1
        elif ch == "[":
            bracket += 1
        elif ch == "]" and bracket > 0:
            bracket -= 1
    return -1


def _strip_generics(text: str) -> str:
    """Remove angle-bracketed generic parameter lists for reliable identifier extraction."""
    out: list[str] = []
    depth = 0
    for ch in text:
        if ch == "<":
            depth += 1
        elif ch == ">" and depth > 0:
            depth -= 1
        elif depth == 0:
            out.append(ch)
    return "".join(out)


def _effective_start_line(raw_header: str, buf_start_line: int) -> tuple[int, int]:
    """Return (annot_start_line, sig_start_line)."""
    stripped_len = len(raw_header) - len(raw_header.lstrip())
    annot_line = buf_start_line + raw_header[:stripped_len].count("\n")
    no_annot = _strip_leading_annotations(raw_header)
    if no_annot:
        idx = raw_header.find(no_annot)
        sig_line = buf_start_line + raw_header[:idx].count("\n") if idx >= 0 else annot_line
    else:
        sig_line = annot_line
    return annot_line, sig_line


def _truncate_initializer(sig: str, max_len: int = 120) -> str:
    eq = _find_top_level_char(sig, "=")
    if eq >= 0 and len(sig) > max_len:
        return sig[:eq].rstrip() + " = ..."
    if len(sig) > max_len + 40:
        return sig[: max_len + 37].rstrip() + "..."
    return sig


def _classify_declaration(
    raw_header: str,
    buf_start_line: int,
    terminator: str,
    active_type: _ActiveType | None,
) -> JavaMember | None:
    annot_line, sig_line = _effective_start_line(raw_header, buf_start_line)
    clean = _collapse_ws(_strip_leading_annotations(raw_header))
    if not clean:
        return None
    # Skip package / import statements at top level
    if clean.startswith("package ") or clean.startswith("import "):
        return None
    # Skip bare static or instance initializer blocks
    if terminator == "{" and clean in ("static",):
        return None

    owner = active_type.name if active_type else ""
    modifiers = _extract_modifiers(clean)
    if active_type and active_type.kind == "interface" and "private" not in modifiers:
        if "public" not in modifiers and "protected" not in modifiers:
            modifiers = ["public", *modifiers]

    # Enum constant handling (before first ';' inside enum)
    if active_type and active_type.kind == "enum" and not active_type.enum_constants_done:
        if terminator in (",", ";") or (
            terminator == "{" and _find_top_level_char(clean, "(") != -1 and not TYPE_KIND_RE.search(clean)
        ):
            # Ensure it's not a method/field/type after an enum with no constants
            m_type = TYPE_KIND_RE.search(clean)
            if not m_type and not AT_INTERFACE_RE.search(clean):
                if terminator == "{":
                    first_tok = IDENT_RE.match(clean)
                    if first_tok and first_tok.group(0) not in MODIFIER_WORDS and first_tok.group(0) not in CONTROL_KEYWORDS:
                        name = first_tok.group(0)
                        return JavaMember(
                            kind="enum_const",
                            name=name,
                            signature=_truncate_initializer(clean),
                            modifiers=["public", "static", "final"],
                            start_line=sig_line,
                            end_line=sig_line,
                            owner=owner,
                            annot_start_line=annot_line,
                        )
                elif terminator in (",", ";"):
                    first_tok = IDENT_RE.match(clean)
                    if first_tok and first_tok.group(0) not in MODIFIER_WORDS:
                        # Check whether this looks like a field/method (e.g., `int x = 1;`)
                        paren = _find_top_level_char(clean, "(")
                        eq = _find_top_level_char(clean, "=")
                        prefix = clean[: min(x for x in (paren, eq, len(clean)) if x >= 0)].strip()
                        if len(prefix.split()) == 1:
                            name = first_tok.group(0)
                            return JavaMember(
                                kind="enum_const",
                                name=name,
                                signature=_truncate_initializer(clean),
                                modifiers=["public", "static", "final"],
                                start_line=sig_line,
                                end_line=sig_line,
                                owner=owner,
                                annot_start_line=annot_line,
                            )

    # Type declarations: @interface, class, interface, enum, record
    eq_pos = _find_top_level_char(clean, "=")
    search_slice = clean[:eq_pos] if eq_pos >= 0 else clean
    paren_pos = _find_top_level_char(search_slice, "(")
    type_search_slice = search_slice[:paren_pos] if paren_pos >= 0 else search_slice

    if terminator == "{":
        m_at = AT_INTERFACE_RE.search(type_search_slice)
        if m_at:
            return JavaMember(
                kind="type",
                name=m_at.group(1),
                signature=clean,
                modifiers=modifiers,
                start_line=sig_line,
                end_line=sig_line,
                owner=owner,
                annot_start_line=annot_line,
            )
        m_type = TYPE_KIND_RE.search(type_search_slice)
        if m_type:
            return JavaMember(
                kind="type",
                name=m_type.group(2),
                signature=clean,
                modifiers=modifiers,
                start_line=sig_line,
                end_line=sig_line,
                owner=owner,
                annot_start_line=annot_line,
            )

    if active_type is None:
        return None

    # Ignore control-flow words
    first_word = clean.split("(", 1)[0].split()[0] if clean.split() else ""
    if first_word in CONTROL_KEYWORDS:
        return None

    # Method or constructor (has '(' at top level before '=')
    if paren_pos >= 0 and (eq_pos < 0 or paren_pos < eq_pos):
        before_paren = clean[:paren_pos].strip()
        idents = IDENT_RE.findall(before_paren)
        if not idents:
            return None
        name = idents[-1]
        if name in CONTROL_KEYWORDS:
            return None
        # Constructor if name equals enclosing type name and no return type token precedes it
        no_mods_prefix = before_paren
        for tok in modifiers:
            if no_mods_prefix.startswith(tok + " "):
                no_mods_prefix = no_mods_prefix[len(tok) + 1 :].lstrip()
        is_ctor = (
            name == active_type.name
            and no_mods_prefix == name
            and terminator == "{"
        )
        return JavaMember(
            kind="ctor" if is_ctor else "method",
            name=name,
            signature=_truncate_initializer(clean, max_len=180),
            modifiers=modifiers,
            start_line=sig_line,
            end_line=sig_line,
            owner=owner,
            annot_start_line=annot_line,
        )

    # Field declaration
    if terminator == ";":
        lhs = clean[:eq_pos].strip() if eq_pos >= 0 else clean
        no_gen = _strip_generics(lhs)
        # Handle comma-separated fields by taking the last identifier before '=' or first top-level ','
        first_chunk = no_gen.split(",", 1)[0].strip()
        idents = IDENT_RE.findall(first_chunk)
        if not idents:
            return None
        name = idents[-1]
        return JavaMember(
            kind="field",
            name=name,
            signature=_truncate_initializer(clean, max_len=120),
            modifiers=modifiers,
            start_line=sig_line,
            end_line=sig_line,
            owner=owner,
            annot_start_line=annot_line,
        )

    return None


def parse_java_file(path: Path) -> JavaFileSummary:
    """Parse a Java source file into package, line count, and declaration list."""
    raw = path.read_text(encoding="utf-8", errors="replace")
    line_count = raw.count("\n") + (1 if raw and not raw.endswith("\n") else 0)
    stripped = _strip_comments_and_strings(raw)

    pkg_match = PACKAGE_RE.search(stripped)
    package = pkg_match.group(1) if pkg_match else ""

    members: list[JavaMember] = []
    type_stack: list[_ActiveType] = []
    open_blocks: list[_OpenBlock] = []

    brace_depth = 0
    paren_depth = 0
    bracket_depth = 0
    line = 1
    buf: list[str] = []
    buf_start_line = 1

    def reset_buf(next_line: int) -> None:
        nonlocal buf_start_line
        buf.clear()
        buf_start_line = next_line

    for ch in stripped:
        if ch == "\n":
            line += 1
        active_type = type_stack[-1] if type_stack else None
        at_member_level = (
            (active_type is None and brace_depth == 0)
            or (active_type is not None and brace_depth == active_type.body_depth)
        )

        if ch == "(":
            paren_depth += 1
            if at_member_level:
                buf.append(ch)
            continue
        if ch == ")":
            if paren_depth > 0:
                paren_depth -= 1
            if at_member_level:
                buf.append(ch)
            continue
        if ch == "[":
            bracket_depth += 1
            if at_member_level:
                buf.append(ch)
            continue
        if ch == "]":
            if bracket_depth > 0:
                bracket_depth -= 1
            if at_member_level:
                buf.append(ch)
            continue

        if ch == "{" and paren_depth == 0 and bracket_depth == 0:
            header = "".join(buf)
            member: JavaMember | None = None
            new_active: _ActiveType | None = None
            if at_member_level:
                member = _classify_declaration(header, buf_start_line, "{", active_type)
                if member is not None:
                    members.append(member)
                    if member.kind == "type":
                        m_type = TYPE_KIND_RE.search(member.signature.split("(", 1)[0])
                        tkind = "@interface" if "@interface " in member.signature else (m_type.group(1) if m_type else "class")
                        new_active = _ActiveType(
                            name=member.name,
                            kind=tkind,
                            body_depth=brace_depth + 1,
                            member=member,
                        )
                        type_stack.append(new_active)
            brace_depth += 1
            open_blocks.append(_OpenBlock(depth_after_open=brace_depth, member=member, active_type=new_active))
            reset_buf(line)
            continue

        if ch == "}" and paren_depth == 0 and bracket_depth == 0:
            if at_member_level and active_type and active_type.kind == "enum" and not active_type.enum_constants_done:
                header = "".join(buf)
                if header.strip():
                    member = _classify_declaration(header, buf_start_line, ";", active_type)
                    if member is not None:
                        member.end_line = line
                        members.append(member)
            if open_blocks and open_blocks[-1].depth_after_open == brace_depth:
                closed = open_blocks.pop()
                if closed.member is not None:
                    closed.member.end_line = line
                if closed.active_type is not None and type_stack and type_stack[-1] is closed.active_type:
                    type_stack.pop()
            if brace_depth > 0:
                brace_depth -= 1
            reset_buf(line)
            continue

        if ch == ";" and paren_depth == 0 and bracket_depth == 0:
            if at_member_level:
                header = "".join(buf)
                member = _classify_declaration(header, buf_start_line, ";", active_type)
                if member is not None:
                    member.end_line = line
                    members.append(member)
                if active_type and active_type.kind == "enum" and not active_type.enum_constants_done:
                    active_type.enum_constants_done = True
            reset_buf(line)
            continue

        if ch == "," and paren_depth == 0 and bracket_depth == 0:
            if at_member_level and active_type and active_type.kind == "enum" and not active_type.enum_constants_done:
                header = "".join(buf)
                member = _classify_declaration(header, buf_start_line, ",", active_type)
                if member is not None:
                    member.end_line = line
                    members.append(member)
                reset_buf(line)
                continue

        if at_member_level:
            if not buf and ch.isspace():
                buf_start_line = line
                continue
            if not buf:
                buf_start_line = line
            buf.append(ch)

    return JavaFileSummary(path=path, package=package, line_count=line_count, members=members)


def extract_slice(path: Path, start_line: int, end_line: int, context: int = 0) -> str:
    """Return L<n>: <line> formatted text for the requested 1-based inclusive line range."""
    lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    total = len(lines)
    if total == 0:
        return ""
    s = max(1, start_line - context)
    e = min(total, end_line + context)
    width = len(str(e))
    return "\n".join(f"L{idx:>{width}}: {lines[idx - 1]}" for idx in range(s, e + 1))
