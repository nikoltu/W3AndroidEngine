package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.HashMap;
import java.util.Map;

/** The fields of one class of a baked particle effect. The files name neither the fields nor their types. */
final class PkbSchema {
	enum Kind {
		BOOL, INT, FLOAT, STRING, LINK, LOCALIZED, RAW
	}

	private final String className;
	private final Kind[] kinds;
	/** Bytes of one value, or of one element of an array. */
	private final int[] sizes;
	private final boolean[] arrays;
	private final Map<String, Integer> ids = new HashMap<>();

	private PkbSchema(final String className, final String fieldList) {
		this.className = className;
		final String[] fields = fieldList.split(" ");
		this.kinds = new Kind[fields.length];
		this.sizes = new int[fields.length];
		this.arrays = new boolean[fields.length];
		for (int id = 0; id < fields.length; id++) {
			final int colon = fields[id].indexOf(':');
			String type = fields[id].substring(colon + 1);
			this.ids.put(fields[id].substring(0, colon), id);
			this.arrays[id] = type.endsWith("[]");
			if (this.arrays[id]) {
				type = type.substring(0, type.length() - 2);
			}
			int width = 1;
			final char last = type.charAt(type.length() - 1);
			if ((last >= '2') && (last <= '4')) {
				width = last - '0';
				type = type.substring(0, type.length() - 1);
			}
			this.kinds[id] = kindOf(type);
			this.sizes[id] = this.kinds[id] == Kind.BOOL ? width : 4 * width;
		}
	}

	private static Kind kindOf(final String type) {
		switch (type) {
		case "bool":
			return Kind.BOOL;
		case "int":
		case "uint":
			return Kind.INT;
		case "float":
			return Kind.FLOAT;
		case "string":
			return Kind.STRING;
		case "link":
			return Kind.LINK;
		case "string_localized":
			return Kind.LOCALIZED;
		case "unknown":
			return Kind.RAW;
		default:
			throw new IllegalArgumentException(type);
		}
	}

	/** Null for a class whose fields are not known. */
	static PkbSchema of(final String className) {
		final String fieldList = fieldsOf(className);
		return fieldList == null ? null : new PkbSchema(className, fieldList);
	}

	String className() {
		return this.className;
	}

	int fieldCount() {
		return this.kinds.length;
	}

	/** Asking for a field the class does not have is a mistake of the caller, not of the file. */
	int id(final String field) {
		final Integer id = this.ids.get(field);
		if (id == null) {
			throw new IllegalArgumentException(this.className + " has no field " + field);
		}
		return id;
	}

	Kind kind(final int id) {
		return this.kinds[id];
	}

	int size(final int id) {
		return this.sizes[id];
	}

	boolean isArray(final int id) {
		return this.arrays[id];
	}

	/** The place of a field in its list is its id in the files. */
	private static String fieldsOf(final String className) {
		switch (className) {
		case "CParticleEffect":
			return "LayerGraph:link LayerGraphCompileCache:link Templates:link[] AttributeFlatList:link "
					+ "BoundsMode:int StaticBoundsMin:float3 StaticBoundsMax:float3 BoundScaleAttributeX:string "
					+ "BoundScaleAttributeY:string BoundScaleAttributeZ:string";
		case "CLayerGraphCompileCache":
			return "EntryPointID:int EntrySlots:link[] LayerSlots:link[] EventSlots:link[] BroadSlots:link[] "
					+ "CoordinateSystem:uint4";
		case "CLayerGraphCompileCache_EntrySlot":
			return "EntryName:string EventSlot:int";
		case "CLayerGraphCompileCache_LayerSlot":
			return "LayerCache:link ParentEventSlots:int[] EventSlots:int[]";
		case "CLayerGraphCompileCache_EventSlot":
			return "EventName:string ParentLayerSlot:int LayerTargets:int[] BroadTargets:int[]";
		case "CLayerCompileCache":
			return "ConstantData:uint4[] RangeData:uint4[] Fields:link[] Attribs:link[] AttribSamplers:link[] "
					+ "Events:link[] SpatialLayers:link[] Samplers:link[] Renderers:link[] "
					+ "BlobCache_IR_TimeVarying:link BlobCache_IR_TimeFixed:link[] BlobCache_Backends:link[] "
					+ "RootEvent:link UsageFlags:uint HasEvolutionSideEffects:bool NeedsEvolveOnDeath:bool "
					+ "PreferredSimLocation:int PreferredStorageSize:int PreferredLocalization:int "
					+ "DeterminismEnabled:bool RandomSeedModifier:uint LODMetricOverride:bool LODDistanceMin:float "
					+ "LODDistanceMax:float";
		case "CLayerCompileCacheAttrib":
			return "AttrName:string AttrDescription:string_localized AttrType:uint AttrDataSemantic:int "
					+ "AttrFlags:uint AttrMinI4:int4 AttrMaxI4:int4 AttrDefaultValueI4:int4 AttrMinF4:float4 "
					+ "AttrMaxF4:float4 AttrDefaultValueF4:float4";
		case "CLayerCompileCacheEvent":
			return "EventName:string EventFlags:uint EventPayload:link[] EventPayloadSizeInBytes:uint";
		case "CLayerCompileCacheEventPayload":
			return "PayloadName:string PayloadType:uint PayloadFootprintInBytes:uint PayloadFlags:uint "
					+ "PayloadKind:uint PayloadRangeSlot:uint";
		case "CLayerCompileCacheSampler":
			return "SamplerName:string Sampler:link SamplerData:string SamplerType:int SamplerUsageFlags:uint";
		case "CLayerCompileCacheRenderer":
			return "RendererClass:int Streams:link[] Properties:link[] FeatureSetPath:string DrawOrder:int";
		case "CLayerCompileCacheRendererProperty":
			return "PropertyName:string PropertyType:int PropertyValueNumeric:uint4 PropertyValueStr:string "
					+ "PropertySemantic:int";
		case "CParticleNodeSamplerData_Curve":
			return "CustomName:string_localized Description:string_localized Active:bool ExecStage:uint "
					+ "ExecFrequency:uint InputPins:link[] OutputPins:link[] WorkspacePosition:int2 "
					+ "WorkspaceRollupState:int ValueType:uint Interpolator:uint MinLimits:float4 MaxLimits:float4 "
					+ "IsProbabilityCurve:bool Quality:uint IsLoopedCurve:bool Times:float[] FloatValues:float[] "
					+ "FloatTangents:float[]";
		case "CParticleNodeSamplerData_EventStream":
			return "CustomName:string_localized Description:string_localized Active:bool ExecStage:uint "
					+ "ExecFrequency:uint InputPins:link[] OutputPins:link[] WorkspacePosition:int2 "
					+ "WorkspaceRollupState:int EventSource:int Times:float[] Payload:link[]";
		case "CParticleNodeSamplerData_Shape":
			return "CustomName:string_localized Description:string_localized Active:bool ExecStage:uint "
					+ "ExecFrequency:uint InputPins:link[] OutputPins:link[] WorkspacePosition:int2 "
					+ "WorkspaceRollupState:int SampleDimensionality:uint TransformTranslate:bool "
					+ "TransformRotate:bool Weight:float Position:float3 EulerOrientation:float3 ShapeType:int "
					+ "BoxDimensions:float3 Radius:float InnerRadius:float NormalizedInnerRadius:float Height:float "
					+ "Hemisphere:bool NonUniformScale:float3 MeshResource:string MeshScale:float3 "
					+ "MeshSamplingMode:uint SubMeshIndex:uint DefaultUvStream:uint DefaultColorStream:uint "
					+ "DensityColorStream:uint DensityChannel:uint";
		case "CCompilerBlobCache":
			return "ClassName:string Identifier:uint Blob:unknown[] Externals:link[] ExternalCalls:link[] "
					+ "EntryPoint:link";
		case "CCompilerBlobCacheExternal":
			return "NameGUID:string TypeName:string NativeType:uint StorageSize:uint MetaType:uint Attributes:uint "
					+ "AccessMask:uint";
		case "CCompilerBlobCacheFunctionDef":
			return "SymbolName:string SymbolSlot:uint FunctionTraits:uint Args:link[]";
		default:
			return null;
		}
	}
}
