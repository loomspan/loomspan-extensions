# TypeSafe executor

Install the unpublished local `ai.loomspan.extensions:loomspan-decisions:0.1.0-SNAPSHOT` artifact
as described in the [pack README](../README.md). It targets the supported
`ai.loomspan.api.extensions.v1.SkillExecutorInvocation` contract. Spring Boot
auto-configuration registers reference-only `default:typesafe`; dependency
installation creates no callable skills. Java classes under the pack's internal
and autoconfigure packages are construction machinery, not supported extension APIs.

Applications declare ordinary `executor: typesafe` YAML leaves in `default` and
invoke their names through `SkillTemplate`. Existing namespace visibility,
configuration ownership, publication and authorization rules still apply.
Framework looks up `loomspan.executor-config.default.typesafe` by executor name.
An absent entry supplies an empty map, so startup requires no TypeSafe settings.
Each invocation requires the consumer's `api_key`. Use a YAML Config Data source
or public namespace publication to preserve arbitrary map keys.

```yaml
loomspan:
  executor-config:
    default:
      typesafe:
        api_key: local-test-key
        base_url: http://127.0.0.1:8089/proxy
```

For this local leaf, one entry supplies both captured namespace views: the key is
read through the consumer view and the endpoint through the owner view.

```yaml
name: repeat-contact
description: Judge whether this is a repeat contact
executor: typesafe
input_schema:
  type: object
  properties:
    ticket: {type: string}
  required: [ticket]
  additionalProperties: false
input_transform:
  language: jslt
  expression: |
    {"model": "jev-latest", "state": .ticket,
     "questions": {"repeat": {"type": "noul",
                             "instructions": "Has this customer contacted support more than once?"}}}
```

The optional leaf setting `config.max_attempts` accepts an integer from 1 to 3.
It limits physical sends per invocation, including the first request. Omitting it
allows three attempts. For a skill that should send only once, use:

```yaml
config:
  max_attempts: 1
```

Invalid values and unknown leaf keys fail at invocation before the first send. The captured owner map accepts `api_key` and `base_url`.
The key is required exclusively from `consumerExecutorConfig().api_key`. Missing,
misspelled, null, blank, non-string or non-header-safe consumer keys fail at
`consumerExecutorConfig.api_key` before sending, even with a valid owner key.
Unused consumer fields are ignored, including unknown fields and any `base_url`
value. Only the owner selects the endpoint. The unused owner key need not be
present or valid; owner allowed-field validation still applies. The consumer key
and owner URL are captured once per invocation and remain stable across retries. Malformed selected settings fail
before sending. An absent `base_url` defaults to
`https://api.typesafe.ai`. Valid credentials are used verbatim. A configured path
prefix stays in place when `/v1/systemone` is appended. See [transport](transport.md)
for header and URL constraints.

Applications supply **resolved values** in these maps, for example using
`SkillReloader.prepare` with an `ExecutionConfiguration` containing a JSON-encoded
map as YAML (see the [recipe Java](../examples/support-triage/src/main/java/ai/loomspan/examples/triage/TriageApplication.java)).
The pack has no environment fallback, `${...}` interpolation, `api-key-ref`
resolution or native model/connection lookup. Framework's native connection
credential map is a different facility and does not resolve executor map values.

## Native requests

A leaf with `input_transform` receives ordinary business input. Framework
validates the declared input schema before applying JSLT and hands the resulting
object to the pack. For direct native input, omit `input_transform` and pass the
complete native request as ordinary input. Both routes supply exactly `model`,
`state` and `questions` through `SkillExecutorInvocation.input()`. `model` is a
nonblank provider model ID. State is text, an object or an array. Question names
stay unchanged. Question objects contain `type`, optional `instructions` and
`criteria`, in the [provider's native forms](provider-contract.md).

| Type | Criteria |
| --- | --- |
| `choice` | Object with 1–255 nonblank option names; values text/object/array/null |
| `noul` | Optional null or object with `"true"`/`"false"` keys and text/object/array/null entries; instructions or criteria must contain descriptive content |
| `score` | Array of 1–10 text/object/array levels, in authored score order |

Instructions accept text/object/array/null. JSON content within state and structured
descriptions remains authored data; domain validation does not inspect arbitrary
data keys to infer capabilities. Images/assets, Box and unknown request/question
fields fail before send. Mixed question types use one request; there is no splitting,
discovery or fallback. Provider/model availability requires an appropriate account
and route; deterministic tests establish integration rather than quality or access.

Native input and structured descriptions preserve present nulls and finite
numbers, including BigDecimal and BigInteger values. The pack copies, validates
and serializes the complete request once per invocation. Retries reuse those
bytes. Cycles, unsupported Java values, nonfinite numbers, nesting above 128
and serialized requests above 32 MiB fail locally.

On the direct route, a value can contain a local Spring `ByteArrayResource`,
`ClassPathResource`, `FileSystemResource` or `PathResource`. The pack reads
content as UTF-8 text during request preparation. Other Resource types fail
before opening. Ordinary URL strings stay text. Choose `FileSystemResource`
for files because this Spring version deprecates `PathResource`. A leaf
that uses JSLT accepts only JSON values through Framework's transform.

## Results, evidence and lifecycle

All successful native JSON is returned as JSON text through the ordinary Java
executor path: full envelopes, unknown fields, refusals, usage, arrays/scalars,
JSON null and quoted strings. No answer extraction, wrapper, generated output
schema, answer/completeness/confidence enforcement or executor `output_schema`
support is added. Consumer bindings use `/answers/...`. Generic Framework runtime
binding checks still apply. Empty/malformed successful JSON fails after one send;
successful-response decoding does not cause a retry. Diagnostic bounds cannot
truncate business results. Business construction/serialization can fail execution.

The existing shared transport performs at most three attempts with fixed bounded
backoff, disables Apache retries/redirects, and checks live cancellation/deadlines.
See [transport](transport.md) for the total versus inactivity bounds and accepted
cooperative cancellation contract. HTTP failures remain execution failures, not
successful JSON responses. Validation occurs each invocation, never at startup or
publication; publication success does not certify provider configuration.

Request, complete response, caught HTTP/IO failure and scheduled retry evidence use
the existing invocation diagnostic facility. They are records within existing
frames (`EXECUTOR_DIAGNOSTIC_RECORDED`), with source content in `data`, developer
severity and explicit message/data capture states. Framework system notices use
`EXECUTOR_DIAGNOSTIC_SYSTEM_NOTICE_RECORDED` without developer severity. Absence of
evidence alone does not establish a capture-failure cause. A notice cannot recover
discarded content. New diagnostic capture failures are contained; existing automatic
observation and business serialization keep their existing semantics.

Optional Console inspection reuses `LOOMSPAN_query_trace_records` and
`LOOMSPAN_read_trace_content`; no separate diagnostic frame, stream, tool, store,
index, cursor, filter or content protocol is added. Developer error severity does
not create an automatic execution failure. Canonical trace content is preserved;
the derived observer journal retains its existing field-name projection behavior.

Framework-accounted usage covers Framework-native model calls. Pack requests/retries
do not reserve native provider-attempt quota; native usage stays in returned JSON
and recorded diagnostics without contributing to authoritative Framework totals.
Zero Framework-accounted usage does not establish measured zero executor usage.
Missing native usage is not substituted with zero. Applications own interpretation.

## Shared owner and namespace consumer configuration

Publish the owner `default` as Public before publishing billing leaves. Startup
configuration uses the same namespace-indexed structure:

```yaml
loomspan:
  executor-config:
    default:
      typesafe:
        base_url: https://typesafe-gateway.example.com
    billing:
      typesafe:
        api_key: example-billing-v1
```

A billing leaf declares `executor: default:typesafe` and optionally
`config: {max_attempts: 2}`. `executorConfig()` supplies the owner's selected
`typesafe` map; `consumerExecutorConfig()` supplies billing's selected map;
`skillConfig()` supplies leaf settings. A support parent reaching billing uses
billing's key. No business input is merged with configuration. For a local leaf,
one entry containing `api_key` and `base_url` supplies equivalent immutable maps
and equal generation IDs through both views. For foreign leaves, the owner can
omit the `typesafe` entry to use the default endpoint. The leaf's namespace
must supply its own `api_key`.
Unused consumer fields, including a different or malformed `base_url`, are ignored.

Publish complete billing documents and only billing settings to rotate its key.
Keep billing Public for foreign parents; omitting visibility makes each new
publication Private:

```java
var config = new ExecutionConfiguration("""
    loomspan:
      executor-config:
        billing:
          typesafe:
            api_key: example-billing-v2
    """);
try (var update = reloader.prepare("billing", billingDocuments, config, NamespaceVisibility.PUBLIC)) {
    reloader.publish(update);
}
```

Publication replaces the complete target generation. Omitting billing's consumer
entry clears it for fresh admissions, which then fail for a missing consumer key
before HTTP; retained public handoffs keep both original
maps. Another consumer and the owner generation ID remain unchanged. Framework
rejects foreign publication sections even if empty. Framework resolves maps by
executor name and enforces visibility. Decisions requires consumer credentials
and selects the owner endpoint. `TypeSafeSettingsTest`, `TypeSafeTransportTest` and
`PublicationConsumerTest` cover local selection, HTTP, retries and retained capture.
