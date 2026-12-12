"""Bounded offline NBT and Sponge schematic operations for the Royale templates."""

from dataclasses import dataclass
from io import BytesIO
import gzip
import struct

BYTE, SHORT, INT, LONG, FLOAT, DOUBLE = range(1,7)
BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(7,13)
NUMBER = {BYTE:">b", SHORT:">h", INT:">i", LONG:">q", FLOAT:">f", DOUBLE:">d"}
MAX_FILE = 16*1024*1024
MAX_TAGS = 2_000_000


def unpack_file(path):
    if path.stat().st_size > MAX_FILE:
        raise ValueError(f"{path}: oversized compressed file")
    with gzip.open(path,"rb") as archive:
        raw=archive.read(MAX_FILE+1)
    if len(raw)>MAX_FILE:
        raise ValueError(f"{path}: oversized uncompressed file")
    reader=Reader(BytesIO(raw))
    if reader.number(">B")!=COMPOUND:
        raise ValueError(f"{path}: expected root compound")
    reader.string()
    record=reader.value(COMPOUND,0)
    if reader.file.read(1):
        raise ValueError(f"{path}: trailing bytes")
    return record


@dataclass
class Reader:
    file: BytesIO
    tags: int=0

    def read(self,size):
        data=self.file.read(size)
        if len(data)!=size:
            raise ValueError("truncated NBT")
        return data

    def number(self,fmt):
        return struct.unpack(fmt,self.read(struct.calcsize(fmt)))[0]

    def string(self):
        return self.read(self.number(">H")).decode("utf-8")

    def count(self, limit=MAX_TAGS):
        n=self.number(">i")
        if not 0<=n<=limit:
            raise ValueError("invalid NBT collection length")
        return n

    def value(self,kind,depth):
        self.tags+=1
        if self.tags>MAX_TAGS or depth>24:
            raise ValueError("NBT tag or nesting limit")
        if kind in NUMBER:
            return self.number(NUMBER[kind])
        if kind==STRING:
            return self.string()
        if kind==BYTE_ARRAY:
            return self.read(self.count(MAX_FILE))
        if kind in (INT_ARRAY,LONG_ARRAY):
            size=4 if kind==INT_ARRAY else 8
            return [n[0] for n in struct.iter_unpack(">i" if size==4 else ">q",self.read(self.count()*size))]
        if kind==LIST:
            entry,count=self.number(">B"),self.count()
            return [self.value(entry,depth+1) for _ in range(count)]
        if kind==COMPOUND:
            result={}
            while kind:=self.number(">B"):
                key=self.string()
                if key in result:
                    raise ValueError("duplicate NBT field")
                result[key]=self.value(kind,depth+1)
            return result
        raise ValueError(f"unknown NBT tag {kind}")


def varints(data, count):
    number=shift=0
    values=[]
    for symbol in data:
        number |= (symbol&127)<<shift
        if symbol&128:
            shift+=7
            if shift>28:
                raise ValueError("oversized block index")
        else:
            values.append(number)
            if len(values)>count:
                raise ValueError("extra schematic blocks")
            number=shift=0
    if shift or len(values)!=count:
        raise ValueError("incomplete schematic blocks")
    return values


def sponge(path):
    root=unpack_file(path)
    data=root.get("Schematic",root)
    version=data["Version"]
    if version not in (2,3):
        raise ValueError(f"unsupported Sponge schematic version {version}")
    size=tuple(data[a] for a in ("Width","Height","Length"))
    w,h,d=size
    volume=w*h*d
    if not all(0<n<=512 for n in size) or volume>4_000_000:
        raise ValueError("schematic is too large")
    block=data.get("Blocks",data)
    palette={idx:name for name,idx in block["Palette"].items()}
    if len(palette)!=len(block["Palette"]):
        raise ValueError("duplicate palette indices")
    indices=varints(block["Data"] if version==3 else block["BlockData"],volume)
    if set(indices)-palette.keys():
        raise ValueError("schematic references an unknown palette index")
    cells={(i%w,i//(w*d),(i//w)%d):palette[idx] for i,idx in enumerate(indices)
           if palette[idx] not in ("minecraft:air","minecraft:cave_air","minecraft:void_air")}
    return data["DataVersion"],size,cells


def text(value):
    data=value.encode("utf-8")
    return struct.pack(">H",len(data))+data


def raw(kind,value):
    if kind in NUMBER:
        return struct.pack(NUMBER[kind],value)
    if kind==STRING:
        return text(value)
    if kind==LIST:
        tag,items=value
        return struct.pack(">Bi",tag,len(items))+b"".join(raw(tag,x) for x in items)
    if kind==COMPOUND:
        return b"".join(bytes((tag,))+text(key)+raw(tag,contents)
                        for key,(tag,contents) in value.items())+b"\0"
    raise ValueError(f"unsupported output tag {kind}")


def parse_state(state):
    name, opening, properties=state.partition("[")
    if not opening:
        return name,{}
    if not properties.endswith("]"):
        raise ValueError(state)
    fields=[item.split("=",1) for item in properties[:-1].split(",")]
    return name,{key:value for key,value in fields}


def template(path,size,cells,data_version,*,block_entities=None):
    """Write structure-template NBT with deterministic palette/state ordering."""
    names=sorted(set(cells.values()))
    palette=[]
    for state in names:
        name,props=parse_state(state)
        tag={"Name":(STRING,name)}
        if props:
            tag["Properties"]=(COMPOUND,{k:(STRING,v) for k,v in sorted(props.items())})
        palette.append(tag)
    states={state:i for i,state in enumerate(names)}
    w,h,d=size
    entries=[]
    for (x,y,z),state in sorted(cells.items(),key=lambda item:(item[0][1],item[0][2],item[0][0])):
        assert 0<=x<w and 0<=y<h and 0<=z<d
        entry = {"pos":(LIST,(INT,(x,y,z))),"state":(INT,states[state])}
        if block_entities and (x, y, z) in block_entities:
            entry["nbt"] = (COMPOUND, block_entities[(x, y, z)])
        entries.append(entry)
    root={"DataVersion":(INT,data_version), "size":(LIST,(INT,size)),
          "palette":(LIST,(COMPOUND,palette)), "blocks":(LIST,(COMPOUND,entries)),
          "entities":(LIST,(COMPOUND,[]))}
    path.parent.mkdir(parents=True,exist_ok=True)
    with gzip.GzipFile(fileobj=BytesIO(),mode="wb",mtime=0) as file:
        file.write(bytes((COMPOUND,))+text("")+raw(COMPOUND,root))
        output=file.fileobj
    path.write_bytes(output.getvalue())
