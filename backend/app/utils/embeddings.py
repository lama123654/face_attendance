# backend/app/utils/embeddings.py
# Converts an embedding (list of numbers) to bytes for MySQL and back.
# Each number takes 4 bytes ("f" = 32-bit float, "<" = fixed byte order).

import struct


def embedding_to_bytes(values):
    return struct.pack(f"<{len(values)}f", *values)


def bytes_to_embedding(data):
    count = len(data) // 4
    return list(struct.unpack(f"<{count}f", data))
