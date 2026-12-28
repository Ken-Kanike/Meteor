{{- define "meteor.fullname" -}}
{{- printf "%s" .Release.Name | trunc 50 | trimSuffix "-" -}}
{{- end -}}

{{- define "meteor.labels" -}}
app.kubernetes.io/part-of: meteor
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ .Chart.Name }}-{{ .Chart.Version }}
{{- end -}}

{{- define "meteor.image" -}}
{{- $root := index . 0 -}}
{{- $part := index . 1 -}}
{{- printf "%s/%s:%s" $root.Values.imageRegistry $part.image (default $root.Chart.AppVersion $part.tag) -}}
{{- end -}}

{{- define "meteor.databaseUrl" -}}
{{- if .Values.postgres.enabled -}}
jdbc:postgresql://{{ include "meteor.fullname" . }}-postgres:5432/meteor
{{- else -}}
{{- required "postgres.url is needed when postgres.enabled is false" .Values.postgres.url -}}
{{- end -}}
{{- end -}}
