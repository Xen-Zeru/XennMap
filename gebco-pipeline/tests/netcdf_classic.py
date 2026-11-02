"""Read the checked-in classic NetCDF fixture without optional scientific packages.

Intentionally supports only CDF-1/2 and the numeric types used by this fixture.
Unsupported formats fail rather than guessing a layout or substituting values.
"""
import struct


class NC:
    def __init__(self, path):
        self.f = open(path, 'rb')
        magic = self.f.read(4)
        if magic not in (b'CDF\x01', b'CDF\x02'):
            self.f.close()
            raise ValueError('Expected classic NetCDF CDF-1/2')
        self.version = magic[3]
        self._uint()  # record count; fixture variables are not record variables
        self.dims = []
        tag, count = self._uint(), self._uint()
        if tag != 10:
            raise ValueError('Missing dimensions')
        for _ in range(count):
            self.dims.append((self._string(), self._uint()))
        self._attributes()
        tag, count = self._uint(), self._uint()
        if tag != 11:
            raise ValueError('Missing variables')
        self.vars = {}
        for _ in range(count):
            name = self._string()
            dims = [self._uint() for _ in range(self._uint())]
            self._attributes()
            kind, size = self._uint(), self._uint()
            offset = self._uint() if self.version == 1 else struct.unpack('>Q', self.f.read(8))[0]
            self.vars[name] = (dims, kind, size, offset)

    def _uint(self):
        return struct.unpack('>I', self.f.read(4))[0]

    def _string(self):
        length = self._uint()
        data = self.f.read(length)
        self.f.read(-length % 4)
        return data.decode()

    def _attributes(self):
        tag, count = self._uint(), self._uint()
        if (tag, count) != (0, 0) and tag != 12:
            raise ValueError('Invalid attribute list')
        for _ in range(count):
            self._string()
            kind = self._uint()
            size = self._uint() * {1: 1, 2: 1, 3: 2, 4: 4, 5: 4, 6: 8}[kind]
            self.f.read(size)
            self.f.read(-size % 4)

    def array(self, name):
        dims, kind, size, offset = self.vars[name]
        self.f.seek(offset)
        width, code = {3: (2, 'h'), 4: (4, 'i'), 5: (4, 'f'), 6: (8, 'd')}[kind]
        return struct.unpack(f'>{size // width}{code}', self.f.read(size))
