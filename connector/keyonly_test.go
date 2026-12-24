package main

import (
	"testing"

	"go.mau.fi/whatsmeow/proto/waE2E"
	"google.golang.org/protobuf/proto"
)

func TestOnlyAGroupKeyIsNotAMessage(t *testing.T) {
	key := &waE2E.SenderKeyDistributionMessage{GroupID: proto.String("g")}
	info := &waE2E.MessageContextInfo{}
	for _, c := range []struct {
		name string
		m    *waE2E.Message
		want bool
	}{
		{"nothing", nil, false},
		{"key", &waE2E.Message{SenderKeyDistributionMessage: key}, true},
		{"key and context", &waE2E.Message{SenderKeyDistributionMessage: key, MessageContextInfo: info}, true},
		{"key and words", &waE2E.Message{SenderKeyDistributionMessage: key, Conversation: proto.String("hi")}, false},
		{"words", &waE2E.Message{Conversation: proto.String("hi"), MessageContextInfo: info}, false},
	} {
		if got := keyOnly(c.m); got != c.want {
			t.Errorf("%s: %v", c.name, got)
		}
	}
}
