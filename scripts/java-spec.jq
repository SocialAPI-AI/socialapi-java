walk(if type == "object" then del(."x-enum-varnames") else . end)
| .components.schemas as $s
| reduce (.paths | paths(type == "object" and has("operationId"))) as $p (.;
    getpath(["paths"] + $p) as $op
    | ([$op.responses | to_entries[] | select(.key | startswith("2"))
        | .value.content["application/json"].schema["$ref"] // empty | split("/")[-1]] | unique) as $refs
    | if ($refs | length) < 2 then . else
        ($op.operationId | (.[0:1] | ascii_upcase) + .[1:] + "Result") as $name
        | .components.schemas[$name] = {
            type: "object",
            properties: ($refs | map($s[.].properties) | add),
            required: ($refs | map($s[.].required // []) | . as $r | .[0] | map(select(. as $f | $r | all(index($f) != null)))) }
        | reduce ($op.responses | keys[] | select(startswith("2"))) as $c (.;
            setpath(["paths"] + $p + ["responses", $c, "content", "application/json", "schema"]; {"$ref": "#/components/schemas/\($name)"}))
      end)
# The spec gives integers no size; these generators would pick 32 bits and overflow (used_bytes).
| walk(if type == "object" and .type == "integer" and (has("format") | not) then .format = "int64" else . end)
